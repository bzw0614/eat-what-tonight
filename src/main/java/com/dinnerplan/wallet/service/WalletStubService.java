package com.dinnerplan.wallet.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dinnerplan.common.api.PageResult;
import com.dinnerplan.common.cache.CacheKeys;
import com.dinnerplan.common.cache.CacheService;
import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;
import com.dinnerplan.common.util.PageUtils;
import com.dinnerplan.space.mapper.CoupleSpaceMemberMapper;
import com.dinnerplan.space.model.CoupleSpaceMember;
import com.dinnerplan.space.service.SpaceService;
import com.dinnerplan.user.mapper.AppUserMapper;
import com.dinnerplan.user.model.AppUser;
import com.dinnerplan.wallet.mapper.CouponTypeMapper;
import com.dinnerplan.wallet.mapper.DailyChoreMapper;
import com.dinnerplan.wallet.mapper.NotificationMapper;
import com.dinnerplan.wallet.mapper.PointAccountMapper;
import com.dinnerplan.wallet.mapper.PointRuleMapper;
import com.dinnerplan.wallet.mapper.PointStreakBonusMapper;
import com.dinnerplan.wallet.mapper.PointTransactionMapper;
import com.dinnerplan.wallet.mapper.UserCouponMapper;
import com.dinnerplan.wallet.mapper.WechatSubscriptionMapper;
import com.dinnerplan.wallet.model.CouponType;
import com.dinnerplan.wallet.model.DailyChore;
import com.dinnerplan.wallet.model.Notification;
import com.dinnerplan.wallet.model.PointAccount;
import com.dinnerplan.wallet.model.PointRule;
import com.dinnerplan.wallet.model.PointStreakBonus;
import com.dinnerplan.wallet.model.PointTransaction;
import com.dinnerplan.wallet.model.UserCoupon;
import com.dinnerplan.wallet.model.WechatSubscription;
import com.dinnerplan.wallet.vo.CouponTypeVO;
import com.dinnerplan.wallet.vo.DailyActionTodayVO;
import com.dinnerplan.wallet.vo.DailyActionVO;
import com.dinnerplan.wallet.vo.NotificationVO;
import com.dinnerplan.wallet.vo.PointTransactionVO;
import com.dinnerplan.wallet.vo.PointsAccountVO;
import com.dinnerplan.wallet.vo.UserCouponVO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 积分 / 卡券业务服务（模块代号 wallet）。
 *
 * <p>劳动积分链路：认领（claim）→ 次日对方确认（confirm）→ 基础分 + 连续天数奖励入账；
 * 对方拒绝（reject）则本次不加分、连续天数中断。连续天数用 Redis bitmap 记录，
 * Redis 不可用时回源 MySQL 的已确认记录。
 *
 * <p>卡券链路：兑换 → 使用 → 对方接受 → 到期确认 → 结算。
 *
 * <p>本模块尚未纳入 {@code scripts/smoke_test.py} 的 241 项检查，验收口径见交付文档。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WalletStubService {

    private final SpaceService spaceService;
    private final PointAccountMapper pointAccountMapper;
    private final DailyChoreMapper dailyChoreMapper;
    private final PointTransactionMapper pointTransactionMapper;
    private final PointRuleMapper pointRuleMapper;
    private final PointStreakBonusMapper pointStreakBonusMapper;
    private final CouponTypeMapper couponTypeMapper;
    private final UserCouponMapper userCouponMapper;
    private final NotificationMapper notificationMapper;
    private final WechatSubscriptionMapper wechatSubscriptionMapper;
    private final NotificationScheduler notificationScheduler;
    private final CoupleSpaceMemberMapper coupleSpaceMemberMapper;
    private final AppUserMapper appUserMapper;
    private final CacheService cacheService;

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final List<String> ACTION_TYPES = List.of("COOK", "WASH");

    /**
     * 查询当前用户的小金库账户。
     *
     * <p>没有账户记录时按 0 返回；待确认积分只累计基础分，确认后的积分才进入余额。</p>
     */
    public PointsAccountVO account(Long userId) {
        Long spaceId = spaceService.requireSpaceId(userId);

        // MyBatis-Plus：按 user_id + space_id 查一条，等价于 select ... limit 1
        PointAccount account = pointAccountMapper.selectOne(
                new LambdaQueryWrapper<PointAccount>()
                        .eq(PointAccount::getUserId, userId)
                        .eq(PointAccount::getSpaceId, spaceId));

        PointsAccountVO vo = new PointsAccountVO();
        if (account != null) {
            vo.setBalance(account.getBalance());
            vo.setTotalEarned(account.getTotalEarned());
            vo.setTotalSpent(account.getTotalSpent());
        } else {
            // 还没有产生过积分时没有账户行，按 0 展示；不要为了查询接口插入数据
            vo.setBalance(0);
            vo.setTotalEarned(0L);
            vo.setTotalSpent(0L);
        }

        // 待确认记录只算基础分；totalPoints 要等对方确认后才写入
        List<DailyChore> choreList = dailyChoreMapper.selectList(
                new LambdaQueryWrapper<DailyChore>()
                        .eq(DailyChore::getUserId, userId)
                        .eq(DailyChore::getSpaceId, spaceId)
                        .eq(DailyChore::getStatus, "PENDING_CONFIRMATION"));
        int pendingPoints = choreList.stream()
                .mapToInt(chore -> chore.getBasePoints() == null ? 0 : chore.getBasePoints())
                .sum();

        // 按空间找另一名成员
        CoupleSpaceMember partner = coupleSpaceMemberMapper.selectOne(
                new LambdaQueryWrapper<CoupleSpaceMember>()
                        .eq(CoupleSpaceMember::getSpaceId, spaceId)
                        .ne(CoupleSpaceMember::getUserId, userId));
        String nickName = "";
        if (partner != null) {
            AppUser user = appUserMapper.selectById(partner.getUserId());
            if (user != null) {
                nickName = user.getNickname() == null ? "TA" : user.getNickname();
            }
        }

        //3、从redis获取连续天数
        int cookStreak = 0;
        int washStreak = 0;
        try{
            cookStreak = getStreakWithRedis(spaceId,userId,"COOK");
            washStreak = getStreakWithRedis(spaceId,userId,"WASH");
        }catch (Exception e){
            log.warn("读取连续天数失败，回源 MySQL");
            cookStreak = getStreakWithMysql(spaceId,userId,"COOK");
            washStreak = getStreakWithMysql(spaceId,userId,"WASH");
        }

        vo.setPendingPoints(pendingPoints);
        vo.setCookStreak(cookStreak);
        vo.setWashStreak(washStreak);
        vo.setPartnerName(nickName);
        return vo;
    }

    /**
     * 从 Redis bitmap 获取连续做饭/刷碗天数。
     *
     * <p>Redis 不可用时抛异常，由 account 回源 MySQL。</p>
     */
    public int getStreakWithRedis(Long spaceId, Long userId,String actionType) {
        String key = CacheKeys.chore(spaceId,userId,actionType);
        return cacheService.getStreak(key);
    }

    /**
     * 从 MySQL 回源连续天数。
     *
     * <p>取最近一条已确认记录，只有劳动日期是今天或昨天才保留 streakDays，否则清零。</p>
     */
    public int getStreakWithMysql(Long spaceId, Long userId, String actionType) {
        DailyChore dailyChore = dailyChoreMapper.selectOne(
                new LambdaQueryWrapper<DailyChore>()
                        .eq(DailyChore::getUserId, userId)
                        .eq(DailyChore::getSpaceId, spaceId)
                        .eq(DailyChore::getActionType, actionType)
                        .eq(DailyChore::getStatus, "CONFIRMED")
                        .orderByDesc(DailyChore::getActionDate)
                        .last("LIMIT 1"));

        if (dailyChore == null || dailyChore.getActionDate() == null) {
            return 0;
        }

        LocalDate today = LocalDate.now();
        LocalDate actionDate = dailyChore.getActionDate();
        // 最近一次劳动是今天或昨天，连续天数仍然有效
        if (actionDate.equals(today) || actionDate.equals(today.minusDays(1))) {
            return dailyChore.getStreakDays() == null ? 0 : dailyChore.getStreakDays();
        }
        return 0;
    }

    /**
     * 分页查询积分明细。
     */
    public PageResult<PointTransactionVO> transactions(Long userId, Integer page, Integer size) {
        Long spaceId = spaceService.requireSpaceId(userId);
        int pageNo = PageUtils.normalizePage(page);
        int pageSize = PageUtils.normalizeSize(size);

        Page<PointTransaction> result = pointTransactionMapper.selectPage(
                new Page<>(pageNo, pageSize),
                new LambdaQueryWrapper<PointTransaction>()
                        .eq(PointTransaction::getSpaceId, spaceId)
                        .eq(PointTransaction::getUserId, userId)
                        .orderByDesc(PointTransaction::getCreatedAt)
                        .orderByDesc(PointTransaction::getId));

        List<PointTransactionVO> records = result.getRecords().stream()
                .map(this::toTransactionVO)
                .toList();

        return PageResult.of(records, result.getTotal(), pageNo, pageSize);
    }

    private PointTransactionVO toTransactionVO(PointTransaction transaction) {
        PointTransactionVO vo = new PointTransactionVO();
        vo.setId(transaction.getId());
        vo.setEntryType(transaction.getEntryType());
        vo.setAmount(transaction.getAmount());
        vo.setBalanceAfter(transaction.getBalanceAfter());
        vo.setRemark(transaction.getRemark());
        vo.setCreatedAt(transaction.getCreatedAt());
        return vo;
    }

    /**
     * 查询今天做饭/刷碗的记录，以及等待当前用户确认的对方劳动。
     */
    public DailyActionTodayVO today(Long userId) {
        Long spaceId = spaceService.requireSpaceId(userId);
        LocalDate today = LocalDate.now(ZONE);
        LocalDateTime now = LocalDateTime.now(ZONE);

        AppUser currentUser = appUserMapper.selectById(userId);
        String currentName = displayName(currentUser, "我");
        CoupleSpaceMember partner = findPartner(spaceId, userId);
        String partnerName = "TA";
        if (partner != null) {
            partnerName = displayName(appUserMapper.selectById(partner.getUserId()), "TA");
        }
        final String partnerDisplayName = partnerName;

        // 当天整个空间只有一条记录，先按动作类型建索引
        List<DailyChore> todayRecords = dailyChoreMapper.selectList(
                new LambdaQueryWrapper<DailyChore>()
                        .eq(DailyChore::getSpaceId, spaceId)
                        .eq(DailyChore::getActionDate, today));
        Map<String, DailyChore> recordByType = new HashMap<>();
        for (DailyChore record : todayRecords) {
            recordByType.put(record.getActionType(), record);
        }

        List<DailyActionVO> actions = new ArrayList<>();
        for (String actionType : ACTION_TYPES) {
            DailyChore record = recordByType.get(actionType);
            if (record == null) {
                actions.add(emptyAction(actionType, today, currentName, true, basePoints(actionType)));
            } else if (Objects.equals(record.getUserId(), userId)) {
                actions.add(toDailyActionVO(record, currentName, true, false, false));
            } else {
                // 对方今天已经认领了这个动作：仍然返回真实记录和头像，
                // 只是当前用户不能再认领，确认操作进入待确认列表。
                actions.add(toDailyActionVO(record, partnerDisplayName, false, false, false));
            }
        }

        // 昨天及更早、已经到确认时间且未过截止时间的对方记录
        List<DailyChore> pending = dailyChoreMapper.selectList(
                new LambdaQueryWrapper<DailyChore>()
                        .eq(DailyChore::getSpaceId, spaceId)
                        .ne(DailyChore::getUserId, userId)
                        .eq(DailyChore::getStatus, "PENDING_CONFIRMATION")
                        .le(DailyChore::getConfirmAvailableAt, now)
                        .gt(DailyChore::getConfirmDeadline, now)
                        .orderByAsc(DailyChore::getActionDate)
                        .orderByAsc(DailyChore::getId));

        List<DailyActionVO> pendingVOs = pending.stream()
                .map(record -> toDailyActionVO(record, partnerDisplayName, false, true, true))
                .toList();

        DailyActionTodayVO vo = new DailyActionTodayVO();
        vo.setDate(today);
        vo.setActions(actions);
        vo.setPendingConfirmations(pendingVOs);
        return vo;
    }

    /**
     * 认领今天的做饭或刷碗。
     *
     * <p>只创建 PENDING_CONFIRMATION 记录，积分要等对方确认后再入账。</p>
     */
    public DailyActionVO claim(Long userId, String actionType) {
        Long spaceId = spaceService.requireSpaceId(userId);
        validateActionType(actionType);
        LocalDate today = LocalDate.now(ZONE);

        DailyChore existing = findTodayChore(spaceId, today, actionType);
        if (existing != null) {
            if (Objects.equals(existing.getUserId(), userId)) {
                // 重复点击时返回原记录，不重复插入
                return toDailyActionVO(existing, currentUserName(userId), true, false, false);
            }
            throw new BizException(ErrorCode.INVALID_STATE, "今天这个动作已经被对方认领");
        }

        DailyChore chore = new DailyChore();
        chore.setSpaceId(spaceId);
        chore.setUserId(userId);
        chore.setActionType(actionType);
        chore.setActionDate(today);
        chore.setStatus("PENDING_CONFIRMATION");
        chore.setBasePoints(basePoints(actionType));
        chore.setBonusPoints(0);
        chore.setTotalPoints(0);
        chore.setStreakDays(0);
        // 次日 00:00 开始确认，后天 00:00 截止
        chore.setConfirmAvailableAt(today.plusDays(1).atStartOfDay());
        chore.setConfirmDeadline(today.plusDays(2).atStartOfDay());

        try {
            dailyChoreMapper.insert(chore);
        } catch (DuplicateKeyException ex) {
            // 并发认领同一动作时，以数据库唯一键为准
            DailyChore duplicate = findTodayChore(spaceId, today, actionType);
            if (duplicate != null && Objects.equals(duplicate.getUserId(), userId)) {
                return toDailyActionVO(duplicate, currentUserName(userId), true, false, false);
            }
            throw new BizException(ErrorCode.INVALID_STATE, "今天这个动作已经被对方认领");
        }

        CoupleSpaceMember partner = findPartner(spaceId, userId);
        if (partner != null) {
            createNotification(spaceId, partner.getUserId(), "CHORE_CONFIRM",
                    "今晚的劳动等待确认",
                    currentUserName(userId) + " 认领了今晚的" + ("COOK".equals(actionType) ? "做饭" : "刷碗"),
                    "DAILY_CHORE", chore.getId(), today.plusDays(1).atTime(9, 0));
        }

        return toDailyActionVO(chore, currentUserName(userId), true, false, false);
    }

    private DailyChore findTodayChore(Long spaceId, LocalDate date, String actionType) {
        return dailyChoreMapper.selectOne(
                new LambdaQueryWrapper<DailyChore>()
                        .eq(DailyChore::getSpaceId, spaceId)
                        .eq(DailyChore::getActionDate, date)
                        .eq(DailyChore::getActionType, actionType));
    }

    private CoupleSpaceMember findPartner(Long spaceId, Long userId) {
        return coupleSpaceMemberMapper.selectOne(
                new LambdaQueryWrapper<CoupleSpaceMember>()
                        .eq(CoupleSpaceMember::getSpaceId, spaceId)
                        .ne(CoupleSpaceMember::getUserId, userId));
    }

    private String currentUserName(Long userId) {
        return displayName(appUserMapper.selectById(userId), "我");
    }

    private String displayName(AppUser user, String fallback) {
        if (user == null || user.getNickname() == null || user.getNickname().isBlank()) {
            return fallback;
        }
        return user.getNickname();
    }

    private int basePoints(String actionType) {
        PointRule rule = pointRuleMapper.selectById(actionType);
        if (rule != null && rule.getBasePoints() != null) {
            return rule.getBasePoints();
        }
        return "COOK".equals(actionType) ? 15 : 10;
    }

    private DailyActionVO emptyAction(String actionType, LocalDate date, String userName,
                                      boolean canClaim, int basePoints) {
        DailyActionVO vo = new DailyActionVO();
        vo.setActionType(actionType);
        vo.setActionDate(date);
        vo.setUserName(userName);
        vo.setMine(true);
        vo.setStatus(null);
        vo.setBasePoints(basePoints);
        vo.setBonusPoints(0);
        vo.setTotalPoints(0);
        vo.setStreakDays(0);
        vo.setCanClaim(canClaim);
        vo.setCanConfirm(false);
        vo.setCanReject(false);
        return vo;
    }

    private DailyActionVO toDailyActionVO(DailyChore chore, String userName, boolean mine,
                                           boolean canConfirm, boolean canReject) {
        DailyActionVO vo = new DailyActionVO();
        vo.setId(chore.getId());
        vo.setActionType(chore.getActionType());
        vo.setActionDate(chore.getActionDate());
        vo.setUserName(userName);
        AppUser actionUser = appUserMapper.selectById(chore.getUserId());
        vo.setUserAvatar(actionUser == null ? null : actionUser.getAvatarUrl());
        vo.setMine(mine);
        vo.setStatus(chore.getStatus());
        vo.setBasePoints(chore.getBasePoints());
        vo.setBonusPoints(chore.getBonusPoints());
        vo.setTotalPoints(chore.getTotalPoints());
        vo.setStreakDays(chore.getStreakDays());
        vo.setCanClaim(false);
        vo.setCanConfirm(canConfirm);
        vo.setCanReject(canReject);
        return vo;
    }

    /**
     * 确认对方的劳动。
     *
     * <p>确认后计算连续奖励、写积分流水并更新账户；只有这一步会加分。
     * 同一确认人重复调用会直接返回已确认结果，不会重复入账。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public DailyActionVO confirm(Long userId, Long actionId) {
        Long spaceId = spaceService.requireSpaceId(userId);
        DailyChore chore = requireChore(spaceId, actionId);

        if (Objects.equals(chore.getUserId(), userId)) {
            throw new BizException(ErrorCode.INVALID_STATE, "不能确认自己的劳动");
        }
        DailyActionVO confirmed = confirmedResult(chore, userId);
        if (confirmed != null) {
            return confirmed;
        }
        if (!"PENDING_CONFIRMATION".equals(chore.getStatus())) {
            throw new BizException(ErrorCode.INVALID_STATE, "这条劳动当前不能确认");
        }
        checkConfirmWindow(chore);

        int base = chore.getBasePoints() == null
                ? basePoints(chore.getActionType()) : chore.getBasePoints();
        int streak = computeStreak(spaceId, chore.getUserId(), chore.getActionType(),
                chore.getActionDate());
        int bonus = streakBonus(chore.getActionType(), streak);
        int total = base + bonus;
        LocalDateTime now = LocalDateTime.now(ZONE);

        // 条件更新：只有仍处于待确认状态的记录能成功，避免并发下重复入账
        int updated = dailyChoreMapper.update(null,
                new LambdaUpdateWrapper<DailyChore>()
                        .eq(DailyChore::getId, actionId)
                        .eq(DailyChore::getSpaceId, spaceId)
                        .eq(DailyChore::getStatus, "PENDING_CONFIRMATION")
                        .set(DailyChore::getStatus, "CONFIRMED")
                        .set(DailyChore::getConfirmerUserId, userId)
                        .set(DailyChore::getConfirmedAt, now)
                        .set(DailyChore::getBasePoints, base)
                        .set(DailyChore::getBonusPoints, bonus)
                        .set(DailyChore::getTotalPoints, total)
                        .set(DailyChore::getStreakDays, streak)
                        .set(DailyChore::getUpdatedAt, now));
        if (updated == 0) {
            DailyChore latest = requireChore(spaceId, actionId);
            DailyActionVO latestResult = confirmedResult(latest, userId);
            if (latestResult != null) {
                return latestResult;
            }
            throw new BizException(ErrorCode.INVALID_STATE, "这条劳动已被处理");
        }

        chore.setStatus("CONFIRMED");
        chore.setConfirmerUserId(userId);
        chore.setConfirmedAt(now);
        chore.setBasePoints(base);
        chore.setBonusPoints(bonus);
        chore.setTotalPoints(total);
        chore.setStreakDays(streak);

        creditChorePoints(chore, base, bonus, userId, streak);
        markStreakAfterCommit(spaceId, chore.getUserId(), chore.getActionType(),
                chore.getActionDate());

        createNotification(spaceId, chore.getUserId(), "CHORE_CONFIRMED",
                "劳动已确认",
                confirmerName(userId) + " 确认了你的" + actionLabel(chore.getActionType())
                        + "，+" + total + " 积分"
                        + (streak > 1 ? "（连续 " + streak + " 天）" : ""),
                "DAILY_CHORE", chore.getId(), now);

        return toDailyActionVO(chore, ownerName(chore), false, false, false);
    }

    /**
     * 拒绝对方的劳动记录。
     *
     * <p>本次不加分，连续天数中断（不写 Redis bitmap），记录保留并带上拒绝原因。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public DailyActionVO reject(Long userId, Long actionId, String reason) {
        Long spaceId = spaceService.requireSpaceId(userId);
        DailyChore chore = requireChore(spaceId, actionId);

        if (Objects.equals(chore.getUserId(), userId)) {
            throw new BizException(ErrorCode.INVALID_STATE, "不能拒绝自己的劳动");
        }
        if ("REJECTED".equals(chore.getStatus())
                && Objects.equals(chore.getConfirmerUserId(), userId)) {
            return toDailyActionVO(chore, ownerName(chore), false, false, false);
        }
        if (!"PENDING_CONFIRMATION".equals(chore.getStatus())) {
            throw new BizException(ErrorCode.INVALID_STATE, "这条劳动当前不能拒绝");
        }
        checkConfirmWindow(chore);

        String rejectReason = reason == null ? null : reason.trim();
        if (rejectReason != null && rejectReason.isEmpty()) {
            rejectReason = null;
        }
        if (rejectReason != null && rejectReason.length() > 200) {
            rejectReason = rejectReason.substring(0, 200);
        }

        LocalDateTime now = LocalDateTime.now(ZONE);
        int updated = dailyChoreMapper.update(null,
                new LambdaUpdateWrapper<DailyChore>()
                        .eq(DailyChore::getId, actionId)
                        .eq(DailyChore::getSpaceId, spaceId)
                        .eq(DailyChore::getStatus, "PENDING_CONFIRMATION")
                        .set(DailyChore::getStatus, "REJECTED")
                        .set(DailyChore::getConfirmerUserId, userId)
                        .set(DailyChore::getRejectReason, rejectReason)
                        .set(DailyChore::getUpdatedAt, now));
        if (updated == 0) {
            DailyChore latest = requireChore(spaceId, actionId);
            if ("REJECTED".equals(latest.getStatus())
                    && Objects.equals(latest.getConfirmerUserId(), userId)) {
                return toDailyActionVO(latest, ownerName(latest), false, false, false);
            }
            throw new BizException(ErrorCode.INVALID_STATE, "这条劳动已被处理");
        }

        chore.setStatus("REJECTED");
        chore.setConfirmerUserId(userId);
        chore.setRejectReason(rejectReason);

        createNotification(spaceId, chore.getUserId(), "CHORE_REJECTED",
                "劳动未被确认",
                confirmerName(userId) + " 没有确认你的" + actionLabel(chore.getActionType())
                        + (rejectReason == null ? "，本次不加分" : "：" + rejectReason),
                "DAILY_CHORE", chore.getId(), now);

        return toDailyActionVO(chore, ownerName(chore), false, false, false);
    }

    private DailyChore requireChore(Long spaceId, Long actionId) {
        if (actionId == null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "劳动记录 ID 不能为空");
        }
        DailyChore chore = dailyChoreMapper.selectOne(
                new LambdaQueryWrapper<DailyChore>()
                        .eq(DailyChore::getId, actionId)
                        .eq(DailyChore::getSpaceId, spaceId));
        if (chore == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        return chore;
    }

    /**
     * 已经由当前用户确认过的记录直接返回，用于重复点击与并发重试的幂等。
     */
    private DailyActionVO confirmedResult(DailyChore chore, Long userId) {
        if (!"CONFIRMED".equals(chore.getStatus())
                || !Objects.equals(chore.getConfirmerUserId(), userId)) {
            return null;
        }
        return toDailyActionVO(chore, ownerName(chore), false, false, false);
    }

    /**
     * 校验确认时间窗：次日 00:00 开始，次日结束截止（认领时写入）。
     */
    private void checkConfirmWindow(DailyChore chore) {
        LocalDateTime now = LocalDateTime.now(ZONE);
        if (chore.getConfirmAvailableAt() != null
                && now.isBefore(chore.getConfirmAvailableAt())) {
            throw new BizException(ErrorCode.INVALID_STATE, "还没到确认时间");
        }
        if (chore.getConfirmDeadline() != null
                && !now.isBefore(chore.getConfirmDeadline())) {
            throw new BizException(ErrorCode.INVALID_STATE, "确认已截止");
        }
    }

    /**
     * 计算含本次劳动在内的连续天数：从劳动日往前数已确认的连续记录。
     */
    private int computeStreak(Long spaceId, Long userId, String actionType, LocalDate actionDate) {
        if (actionDate == null) {
            return 1;
        }
        List<DailyChore> confirmed = dailyChoreMapper.selectList(
                new LambdaQueryWrapper<DailyChore>()
                        .eq(DailyChore::getSpaceId, spaceId)
                        .eq(DailyChore::getUserId, userId)
                        .eq(DailyChore::getActionType, actionType)
                        .eq(DailyChore::getStatus, "CONFIRMED")
                        .lt(DailyChore::getActionDate, actionDate)
                        .orderByDesc(DailyChore::getActionDate));
        int streak = 1;
        LocalDate expected = actionDate.minusDays(1);
        for (DailyChore item : confirmed) {
            LocalDate date = item.getActionDate();
            if (date == null) {
                continue;
            }
            if (date.equals(expected)) {
                streak++;
                expected = expected.minusDays(1);
            } else if (date.isBefore(expected)) {
                break;
            }
        }
        return streak;
    }

    /**
     * 连续奖励 = 里程碑奖励（恰好达到某天）+ 长期连续每日额外分。
     */
    private int streakBonus(String actionType, int streak) {
        int bonus = 0;
        PointStreakBonus milestone = pointStreakBonusMapper.selectOne(
                new LambdaQueryWrapper<PointStreakBonus>()
                        .eq(PointStreakBonus::getActionType, actionType)
                        .eq(PointStreakBonus::getStreakDay, streak));
        if (milestone != null && milestone.getBonusPoints() != null) {
            bonus += milestone.getBonusPoints();
        }
        PointRule rule = pointRuleMapper.selectById(actionType);
        if (rule != null
                && rule.getLongStreakAfterDays() != null
                && rule.getLongStreakExtraPoints() != null
                && streak > rule.getLongStreakAfterDays()) {
            bonus += rule.getLongStreakExtraPoints();
        }
        return bonus;
    }

    /**
     * 把基础分与连续奖励写入账户和流水；同一 chore 的唯一键保证不会重复入账。
     */
    private void creditChorePoints(DailyChore chore, int base, int bonus,
                                   Long confirmerUserId, int streak) {
        PointAccount account = getOrCreateAccount(chore.getUserId(), chore.getSpaceId());
        if (account == null || lockAccount(chore.getUserId(), chore.getSpaceId()) == null) {
            throw new BizException(ErrorCode.INTERNAL, "积分账户不存在");
        }
        String label = actionLabel(chore.getActionType());
        if (base > 0) {
            addChoreTransaction(chore, base, "CHORE_BASE", confirmerUserId, "确认" + label);
        }
        if (bonus > 0) {
            addChoreTransaction(chore, bonus, "CHORE_BONUS", confirmerUserId,
                    label + "连续 " + streak + " 天奖励");
        }
    }

    private void addChoreTransaction(DailyChore chore, int amount, String entryType,
                                     Long confirmerUserId, String remark) {
        if (pointAccountMapper.addEarned(chore.getUserId(), chore.getSpaceId(), amount) == 0) {
            throw new BizException(ErrorCode.INTERNAL, "积分入账失败");
        }
        PointAccount account = findAccount(chore.getUserId(), chore.getSpaceId());
        PointTransaction transaction = new PointTransaction();
        transaction.setSpaceId(chore.getSpaceId());
        transaction.setUserId(chore.getUserId());
        transaction.setEntryType(entryType);
        transaction.setAmount(amount);
        transaction.setBalanceAfter(account == null ? 0 : account.getBalance());
        transaction.setBizType("DAILY_CHORE");
        transaction.setBizId(chore.getId());
        transaction.setCounterpartyUserId(confirmerUserId);
        transaction.setRemark(remark);
        pointTransactionMapper.insert(transaction);
    }

    /**
     * 连续天数 bitmap 在事务提交后写入，避免回滚时留下脏标记。
     */
    private void markStreakAfterCommit(Long spaceId, Long userId, String actionType,
                                       LocalDate actionDate) {
        if (actionDate == null) {
            return;
        }
        Runnable task = () -> {
            try {
                cacheService.markedConfirmed(CacheKeys.chore(spaceId, userId, actionType), actionDate);
            } catch (Exception ex) {
                log.warn("写入连续天数 bitmap 失败: spaceId={}, userId={}, actionType={}",
                        spaceId, userId, actionType, ex);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    private String ownerName(DailyChore chore) {
        return displayName(appUserMapper.selectById(chore.getUserId()), "TA");
    }

    private String confirmerName(Long userId) {
        return displayName(appUserMapper.selectById(userId), "对方");
    }

    private String actionLabel(String actionType) {
        return "COOK".equals(actionType) ? "做饭" : "刷碗";
    }

    /**
     * 查询兑换商城上架的卡券。
     */
    public List<CouponTypeVO> mall(Long userId) {
        spaceService.requireSpaceId(userId);
        List<CouponType> types = couponTypeMapper.selectList(
                new LambdaQueryWrapper<CouponType>()
                        .eq(CouponType::getStatus, "ENABLED")
                        .orderByAsc(CouponType::getSort)
                        .orderByAsc(CouponType::getId));
        return types.stream().map(this::toCouponTypeVO).toList();
    }

    private CouponTypeVO toCouponTypeVO(CouponType type) {
        CouponTypeVO vo = new CouponTypeVO();
        vo.setId(type.getId());
        vo.setCode(type.getCode());
        vo.setName(type.getName());
        vo.setDescription(type.getDescription());
        vo.setPointsPrice(type.getPointsPrice());
        vo.setSort(type.getSort());
        return vo;
    }

    /**
     * 查询我的卡券，包括我持有的和对方指定我执行的卡券。
     */
    public List<UserCouponVO> myCoupons(Long userId, String status) {
        Long spaceId = spaceService.requireSpaceId(userId);
        LocalDateTime now = LocalDateTime.now(ZONE);

        LambdaQueryWrapper<UserCoupon> query = new LambdaQueryWrapper<UserCoupon>()
                .eq(UserCoupon::getSpaceId, spaceId)
                .and(wrapper -> wrapper
                        .eq(UserCoupon::getOwnerUserId, userId)
                        .or()
                        .eq(UserCoupon::getCounterpartyUserId, userId))
                .orderByDesc(UserCoupon::getCreatedAt)
                .orderByDesc(UserCoupon::getId);
        if (status != null && !status.isBlank()) {
            query.eq(UserCoupon::getStatus, status);
        }

        List<UserCoupon> coupons = userCouponMapper.selectList(query);
        if (coupons.isEmpty()) {
            return List.of();
        }

        List<Long> typeIds = coupons.stream()
                .map(UserCoupon::getCouponTypeId)
                .distinct()
                .toList();
        Map<Long, CouponType> typeMap = new HashMap<>();
        for (CouponType type : couponTypeMapper.selectBatchIds(typeIds)) {
            typeMap.put(type.getId(), type);
        }

        Map<Long, String> userNames = new HashMap<>();
        for (UserCoupon coupon : coupons) {
            userNames.computeIfAbsent(coupon.getOwnerUserId(),
                    id -> displayName(appUserMapper.selectById(id), "TA"));
            if (coupon.getCounterpartyUserId() != null) {
                userNames.computeIfAbsent(coupon.getCounterpartyUserId(),
                        id -> displayName(appUserMapper.selectById(id), "TA"));
            }
        }

        return coupons.stream()
                .map(coupon -> toUserCouponVO(coupon, userId, now, typeMap, userNames))
                .toList();
    }

    private UserCouponVO toUserCouponVO(UserCoupon coupon, Long userId, LocalDateTime now,
                                        Map<Long, CouponType> typeMap,
                                        Map<Long, String> userNames) {
        CouponType type = typeMap.get(coupon.getCouponTypeId());
        boolean owner = Objects.equals(coupon.getOwnerUserId(), userId);
        boolean target = Objects.equals(coupon.getCounterpartyUserId(), userId);

        UserCouponVO vo = new UserCouponVO();
        vo.setId(coupon.getId());
        vo.setCouponTypeId(coupon.getCouponTypeId());
        vo.setCode(type == null ? null : type.getCode());
        vo.setName(type == null ? "卡券" : type.getName());
        vo.setDescription(type == null ? null : type.getDescription());
        vo.setPointsCost(coupon.getPointsCost());
        vo.setStatus(coupon.getStatus());
        vo.setRole(owner ? "OWNER" : "TARGET");
        vo.setOwnerName(userNames.get(coupon.getOwnerUserId()));
        vo.setCounterpartyName(coupon.getCounterpartyUserId() == null
                ? null : userNames.get(coupon.getCounterpartyUserId()));
        vo.setAcceptedAt(coupon.getAcceptedAt());
        vo.setCompletionDueAt(coupon.getCompletionDueAt());
        vo.setCanUse(owner && "UNUSED".equals(coupon.getStatus()));
        vo.setCanAccept(target && "PENDING_ACCEPT".equals(coupon.getStatus()));
        vo.setCanReject(target && "PENDING_ACCEPT".equals(coupon.getStatus()));
        vo.setCanConfirm(owner
                && "PENDING_COMPLETION".equals(coupon.getStatus())
                && coupon.getCompletionDueAt() != null
                && !coupon.getCompletionDueAt().isAfter(now));
        vo.setCreatedAt(coupon.getCreatedAt());
        return vo;
    }

    /**
     * 用积分兑换一张卡券。
     *
     * <p>扣积分、写流水和生成卡券必须在同一事务里；requestNo 用于幂等。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public UserCouponVO redeem(Long userId, Long couponTypeId, String requestNo) {
        if (requestNo == null || requestNo.isBlank()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "requestNo 不能为空");
        }
        if (couponTypeId == null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "couponTypeId 不能为空");
        }

        Long spaceId = spaceService.requireSpaceId(userId);

        // 同一个 requestNo 重复请求时直接返回原卡券，避免重复扣积分
        UserCoupon existing = userCouponMapper.selectOne(
                new LambdaQueryWrapper<UserCoupon>()
                        .eq(UserCoupon::getSpaceId, spaceId)
                        .eq(UserCoupon::getOwnerUserId, userId)
                        .eq(UserCoupon::getRequestNo, requestNo));
        if (existing != null) {
            return toRedeemedCouponVO(existing, userId);
        }

        CouponType couponType = couponTypeMapper.selectOne(
                new LambdaQueryWrapper<CouponType>()
                        .eq(CouponType::getId, couponTypeId)
                        .eq(CouponType::getStatus, "ENABLED"));
        if (couponType == null) {
            throw new BizException(ErrorCode.COUPON_EXISTS, "该卡券不存在或未启用");
        }

        int points = couponType.getPointsPrice();
        // 条件更新：余额不足时受影响行数为 0，避免并发超扣
        int deducted = pointAccountMapper.deduct(userId, spaceId, points);
        if (deducted == 0) {
            throw new BizException(ErrorCode.ENOUGH_POINT);
        }

        PointAccount account = pointAccountMapper.selectOne(
                new LambdaQueryWrapper<PointAccount>()
                        .eq(PointAccount::getSpaceId, spaceId)
                        .eq(PointAccount::getUserId, userId));

        LocalDateTime now = LocalDateTime.now(ZONE);
        UserCoupon coupon = new UserCoupon();
        coupon.setSpaceId(spaceId);
        coupon.setOwnerUserId(userId);
        coupon.setCouponTypeId(couponTypeId);
        coupon.setPointsCost(points);
        coupon.setStatus("UNUSED");
        coupon.setRequestNo(requestNo);
        coupon.setRedeemedAt(now);
        coupon.setCreatedAt(now);
        coupon.setUpdatedAt(now);
        coupon.setVersion(0);
        userCouponMapper.insert(coupon);

        PointTransaction transaction = new PointTransaction();
        transaction.setSpaceId(spaceId);
        transaction.setUserId(userId);
        transaction.setEntryType("COUPON_REDEEM");
        transaction.setAmount(-points);
        transaction.setBalanceAfter(account == null ? 0 : account.getBalance());
        transaction.setBizType("USER_COUPON");
        transaction.setBizId(coupon.getId());
        transaction.setRemark("兑换" + couponType.getName());
        pointTransactionMapper.insert(transaction);

        return toRedeemedCouponVO(coupon, userId);
    }

    private UserCouponVO toRedeemedCouponVO(UserCoupon coupon, Long userId) {
        CouponType type = couponTypeMapper.selectById(coupon.getCouponTypeId());
        UserCouponVO vo = new UserCouponVO();
        vo.setId(coupon.getId());
        vo.setCouponTypeId(coupon.getCouponTypeId());
        vo.setCode(type == null ? null : type.getCode());
        vo.setName(type == null ? "卡券" : type.getName());
        vo.setDescription(type == null ? null : type.getDescription());
        vo.setPointsCost(coupon.getPointsCost());
        vo.setStatus(coupon.getStatus());
        vo.setRole("OWNER");
        vo.setOwnerName(currentUserName(userId));
        vo.setCounterpartyName(coupon.getCounterpartyUserId() == null
                ? null
                : displayName(appUserMapper.selectById(coupon.getCounterpartyUserId()), "TA"));
        vo.setAcceptedAt(coupon.getAcceptedAt());
        vo.setCompletionDueAt(coupon.getCompletionDueAt());
        vo.setCanUse("UNUSED".equals(coupon.getStatus()));
        vo.setCanAccept(false);
        vo.setCanReject(false);
        vo.setCanConfirm(false);
        vo.setCreatedAt(coupon.getCreatedAt());
        return vo;
    }

    /**
     * 使用一张未使用的卡券，并通知对方接受。
     */
    @Transactional(rollbackFor = Exception.class)
    public UserCouponVO use(Long userId, Long userCouponId, String requestNo) {
        if (requestNo == null || requestNo.isBlank()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "requestNo 不能为空");
        }
        if (userCouponId == null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "userCouponId 不能为空");
        }

        Long spaceId = spaceService.requireSpaceId(userId);
        UserCoupon coupon = userCouponMapper.selectOne(
                new LambdaQueryWrapper<UserCoupon>()
                        .eq(UserCoupon::getId, userCouponId)
                        .eq(UserCoupon::getSpaceId, spaceId)
                        .eq(UserCoupon::getOwnerUserId, userId));
        if (coupon == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }

        // 重复使用直接返回已进入待接受状态的卡券
        if ("PENDING_ACCEPT".equals(coupon.getStatus())) {
            return toRedeemedCouponVO(coupon, userId);
        }
        if (!"UNUSED".equals(coupon.getStatus())) {
            throw new BizException(ErrorCode.INVALID_STATE, "这张卡券当前不能使用");
        }

        CoupleSpaceMember partner = findPartner(spaceId, userId);
        if (partner == null) {
            throw new BizException(ErrorCode.INVALID_STATE, "空间里没有另一名成员");
        }

        LocalDateTime now = LocalDateTime.now(ZONE);
        // 条件更新，避免两个人同时点使用时重复进入待接受
        int updated = userCouponMapper.update(null,
                new LambdaUpdateWrapper<UserCoupon>()
                        .eq(UserCoupon::getId, userCouponId)
                        .eq(UserCoupon::getSpaceId, spaceId)
                        .eq(UserCoupon::getOwnerUserId, userId)
                        .eq(UserCoupon::getStatus, "UNUSED")
                        .set(UserCoupon::getStatus, "PENDING_ACCEPT")
                        .set(UserCoupon::getCounterpartyUserId, partner.getUserId())
                        .set(UserCoupon::getUsedAt, now)
                        .set(UserCoupon::getUpdatedAt, now));

        if (updated == 0) {
            UserCoupon latest = userCouponMapper.selectById(userCouponId);
            if (latest != null && "PENDING_ACCEPT".equals(latest.getStatus())) {
                return toRedeemedCouponVO(latest, userId);
            }
            throw new BizException(ErrorCode.INVALID_STATE, "这张卡券当前不能使用");
        }

        coupon.setStatus("PENDING_ACCEPT");
        coupon.setCounterpartyUserId(partner.getUserId());
        coupon.setUsedAt(now);
        coupon.setUpdatedAt(now);

        CouponType usedType = couponTypeMapper.selectById(coupon.getCouponTypeId());
        createNotification(spaceId, partner.getUserId(), "COUPON_ACCEPT",
                "对方使用了一张卡券",
                currentUserName(userId) + " 使用了「" + (usedType == null ? "卡券" : usedType.getName()) + "」，请接受或拒绝",
                "USER_COUPON", coupon.getId(), now);

        return toRedeemedCouponVO(coupon, userId);
    }

    /**
     * 执行人接受卡券。
     *
     * <p>接受后设置三天后的完成确认时间，并创建提醒。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public UserCouponVO accept(Long userId, Long userCouponId) {
        if (userCouponId == null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "userCouponId 不能为空");
        }

        Long spaceId = spaceService.requireSpaceId(userId);
        UserCoupon coupon = userCouponMapper.selectOne(
                new LambdaQueryWrapper<UserCoupon>()
                        .eq(UserCoupon::getId, userCouponId)
                        .eq(UserCoupon::getSpaceId, spaceId));
        if (coupon == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        if (!Objects.equals(coupon.getCounterpartyUserId(), userId)) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }

        // 重复接受直接返回已接受的卡券
        if ("PENDING_COMPLETION".equals(coupon.getStatus())) {
            return toTargetCouponVO(coupon, userId);
        }
        if (!"PENDING_ACCEPT".equals(coupon.getStatus())) {
            throw new BizException(ErrorCode.INVALID_STATE, "这张卡券当前不能接受");
        }

        LocalDateTime now = LocalDateTime.now(ZONE);
        LocalDateTime completionDueAt = now.plusDays(3);
        LocalDateTime confirmDeadline = completionDueAt.plusDays(1);

        // 条件更新，避免重复接受或并发接受
        int updated = userCouponMapper.update(null,
                new LambdaUpdateWrapper<UserCoupon>()
                        .eq(UserCoupon::getId, userCouponId)
                        .eq(UserCoupon::getSpaceId, spaceId)
                        .eq(UserCoupon::getCounterpartyUserId, userId)
                        .eq(UserCoupon::getStatus, "PENDING_ACCEPT")
                        .set(UserCoupon::getStatus, "PENDING_COMPLETION")
                        .set(UserCoupon::getAcceptedAt, now)
                        .set(UserCoupon::getAcceptedByUserId, userId)
                        .set(UserCoupon::getCompletionDueAt, completionDueAt)
                        .set(UserCoupon::getCompletionConfirmDeadline, confirmDeadline)
                        .set(UserCoupon::getUpdatedAt, now));

        if (updated == 0) {
            UserCoupon latest = userCouponMapper.selectById(userCouponId);
            if (latest != null && "PENDING_COMPLETION".equals(latest.getStatus())) {
                return toTargetCouponVO(latest, userId);
            }
            throw new BizException(ErrorCode.INVALID_STATE, "这张卡券当前不能接受");
        }

        coupon.setStatus("PENDING_COMPLETION");
        coupon.setAcceptedAt(now);
        coupon.setAcceptedByUserId(userId);
        coupon.setCompletionDueAt(completionDueAt);
        coupon.setCompletionConfirmDeadline(confirmDeadline);
        coupon.setUpdatedAt(now);

        CouponType couponType = couponTypeMapper.selectById(coupon.getCouponTypeId());
        createNotification(spaceId, coupon.getOwnerUserId(), "COUPON_ACCEPTED",
                "对方接受了卡券",
                "对方接受了「" + (couponType == null ? "卡券" : couponType.getName()) + "」",
                "USER_COUPON", coupon.getId(), now);
        createNotification(spaceId, coupon.getOwnerUserId(), "COUPON_COMPLETE",
                "卡券可以确认完成了",
                "「" + (couponType == null ? "卡券" : couponType.getName()) + "」已到确认时间，请确认是否完成",
                "USER_COUPON", coupon.getId(), completionDueAt);

        return toTargetCouponVO(coupon, userId);
    }

    private UserCouponVO toTargetCouponVO(UserCoupon coupon, Long userId) {
        CouponType type = couponTypeMapper.selectById(coupon.getCouponTypeId());
        UserCouponVO vo = new UserCouponVO();
        vo.setId(coupon.getId());
        vo.setCouponTypeId(coupon.getCouponTypeId());
        vo.setCode(type == null ? null : type.getCode());
        vo.setName(type == null ? "卡券" : type.getName());
        vo.setDescription(type == null ? null : type.getDescription());
        vo.setPointsCost(coupon.getPointsCost());
        vo.setStatus(coupon.getStatus());
        vo.setRole("TARGET");
        vo.setOwnerName(displayName(appUserMapper.selectById(coupon.getOwnerUserId()), "TA"));
        vo.setCounterpartyName(currentUserName(userId));
        vo.setAcceptedAt(coupon.getAcceptedAt());
        vo.setCompletionDueAt(coupon.getCompletionDueAt());
        vo.setCanUse(false);
        vo.setCanAccept(false);
        vo.setCanReject(false);
        vo.setCanConfirm(false);
        vo.setCreatedAt(coupon.getCreatedAt());
        return vo;
    }

    /**
     * 执行人拒绝卡券。
     *
     * <p>卡券结束，退还拥有者兑换时支付的积分。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public UserCouponVO rejectCoupon(Long userId, Long userCouponId, String reason) {
        if (userCouponId == null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "userCouponId 不能为空");
        }

        Long spaceId = spaceService.requireSpaceId(userId);
        UserCoupon coupon = userCouponMapper.selectOne(
                new LambdaQueryWrapper<UserCoupon>()
                        .eq(UserCoupon::getId, userCouponId)
                        .eq(UserCoupon::getSpaceId, spaceId));
        if (coupon == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        if (!Objects.equals(coupon.getCounterpartyUserId(), userId)) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }

        // 重复拒绝直接返回，避免重复退款
        if ("REJECTED".equals(coupon.getStatus())) {
            return toTargetCouponVO(coupon, userId);
        }

        if (!"PENDING_ACCEPT".equals(coupon.getStatus())) {
            throw new BizException(ErrorCode.INVALID_STATE, "这张卡券当前不能拒绝");
        }

        String rejectReason = reason;
        if (rejectReason != null && rejectReason.length() > 200) {
            rejectReason = rejectReason.substring(0, 200);
        }

        LocalDateTime now = LocalDateTime.now(ZONE);
        // 条件更新，保证只有一次拒绝能成功
        int updated = userCouponMapper.update(null,
                new LambdaUpdateWrapper<UserCoupon>()
                        .eq(UserCoupon::getId, userCouponId)
                        .eq(UserCoupon::getSpaceId, spaceId)
                        .eq(UserCoupon::getCounterpartyUserId, userId)
                        .eq(UserCoupon::getStatus, "PENDING_ACCEPT")
                        .set(UserCoupon::getStatus, "REJECTED")
                        .set(UserCoupon::getRejectReason, rejectReason)
                        .set(UserCoupon::getUpdatedAt, now));

        if (updated == 0) {
            UserCoupon latest = userCouponMapper.selectById(userCouponId);
            if (latest != null && "REJECTED".equals(latest.getStatus())) {
                return toTargetCouponVO(latest, userId);
            }
            throw new BizException(ErrorCode.INVALID_STATE, "这张卡券当前不能拒绝");
        }

        // 退还拥有者兑换时支付的积分
        int refunded = pointAccountMapper.refund(
                coupon.getOwnerUserId(), spaceId, coupon.getPointsCost());
        if (refunded == 0) {
            throw new BizException(ErrorCode.POINT_ACCOUNT_EXISTS, "卡券拥有者的积分账户不存在");
        }

        PointAccount ownerAccount = pointAccountMapper.selectOne(
                new LambdaQueryWrapper<PointAccount>()
                        .eq(PointAccount::getSpaceId, spaceId)
                        .eq(PointAccount::getUserId, coupon.getOwnerUserId()));

        PointTransaction transaction = new PointTransaction();
        transaction.setSpaceId(spaceId);
        transaction.setUserId(coupon.getOwnerUserId());
        transaction.setEntryType("COUPON_REFUND");
        transaction.setAmount(coupon.getPointsCost());
        transaction.setBalanceAfter(ownerAccount == null ? 0 : ownerAccount.getBalance());
        transaction.setBizType("USER_COUPON");
        transaction.setBizId(coupon.getId());
        transaction.setRemark("卡券被拒绝，退还积分");
        pointTransactionMapper.insert(transaction);

        coupon.setStatus("REJECTED");
        coupon.setRejectReason(rejectReason);
        coupon.setUpdatedAt(now);

        createNotification(spaceId, coupon.getOwnerUserId(), "COUPON_REJECT",
                "卡券被拒绝了",
                rejectReason == null ? "对方拒绝了卡券，积分已退还" : "对方拒绝了卡券：" + rejectReason,
                "USER_COUPON", coupon.getId(), now);

        return toTargetCouponVO(coupon, userId);
    }

    /**
     * 拥有者确认卡券是否完成，并结算双方积分。
     *
     * @param completed true=已完成，对方获得 20%；false=未完成，对方扣 40%，拥有者获得补偿
     */
    @Transactional(rollbackFor = Exception.class)
    public UserCouponVO confirmCompletion(Long userId, Long userCouponId, boolean completed) {
        if (userCouponId == null) {
            throw new BizException(ErrorCode.INVALID_PARAM, "userCouponId 不能为空");
        }

        Long spaceId = spaceService.requireSpaceId(userId);
        UserCoupon coupon = userCouponMapper.selectOne(
                new LambdaQueryWrapper<UserCoupon>()
                        .eq(UserCoupon::getId, userCouponId)
                        .eq(UserCoupon::getSpaceId, spaceId));
        if (coupon == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        if (!Objects.equals(coupon.getOwnerUserId(), userId)) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }

        // 已经结算过，直接返回，避免重复加减积分
        if ("COMPLETED".equals(coupon.getStatus()) || "FAILED".equals(coupon.getStatus())) {
            return toRedeemedCouponVO(coupon, userId);
        }
        if (!"PENDING_COMPLETION".equals(coupon.getStatus())) {
            throw new BizException(ErrorCode.INVALID_STATE, "这张卡券当前不能确认完成");
        }
        if (coupon.getCompletionDueAt() == null
                || LocalDateTime.now(ZONE).isBefore(coupon.getCompletionDueAt())) {
            throw new BizException(ErrorCode.INVALID_STATE, "还没到确认完成的时间");
        }
        if (coupon.getCounterpartyUserId() == null) {
            throw new BizException(ErrorCode.INVALID_STATE, "卡券没有执行人");
        }

        LocalDateTime now = LocalDateTime.now(ZONE);
        String finalStatus = completed ? "COMPLETED" : "FAILED";
        String completionResult = completed ? "DONE" : "NOT_DONE";
        String groupNo = UUID.randomUUID().toString();
        int pointsCost = coupon.getPointsCost() == null ? 0 : coupon.getPointsCost();

        // 先抢占状态，避免拥有者重复点击导致重复结算
        int updated = userCouponMapper.update(null,
                new LambdaUpdateWrapper<UserCoupon>()
                        .eq(UserCoupon::getId, userCouponId)
                        .eq(UserCoupon::getSpaceId, spaceId)
                        .eq(UserCoupon::getOwnerUserId, userId)
                        .eq(UserCoupon::getStatus, "PENDING_COMPLETION")
                        .set(UserCoupon::getStatus, finalStatus)
                        .set(UserCoupon::getCompletionResult, completionResult)
                        .set(UserCoupon::getCompletedAt, now)
                        .set(UserCoupon::getSettledAt, now)
                        .set(UserCoupon::getSettlementGroupNo, groupNo)
                        .set(UserCoupon::getUpdatedAt, now));
        if (updated == 0) {
            UserCoupon latest = userCouponMapper.selectById(userCouponId);
            if (latest != null
                    && ("COMPLETED".equals(latest.getStatus()) || "FAILED".equals(latest.getStatus()))) {
                return toRedeemedCouponVO(latest, userId);
            }
            throw new BizException(ErrorCode.INVALID_STATE, "这张卡券当前不能确认完成");
        }

        PointAccount targetAccount = getOrCreateAccount(coupon.getCounterpartyUserId(), spaceId);
        PointAccount ownerAccount = getOrCreateAccount(userId, spaceId);
        if (targetAccount == null || ownerAccount == null) {
            throw new BizException(ErrorCode.INTERNAL, "积分账户不存在");
        }

        if (completed) {
            int reward = pointsCost * 20 / 100;
            if (reward > 0) {
                // 锁住执行人的账户，保证 balanceAfter 准确
                targetAccount = lockAccount(coupon.getCounterpartyUserId(), spaceId);
                if (targetAccount == null
                        || pointAccountMapper.addEarned(coupon.getCounterpartyUserId(), spaceId, reward) == 0) {
                    throw new BizException(ErrorCode.INTERNAL, "写入完成奖励失败");
                }
                targetAccount = findAccount(coupon.getCounterpartyUserId(), spaceId);

                PointTransaction transaction = new PointTransaction();
                transaction.setSpaceId(spaceId);
                transaction.setUserId(coupon.getCounterpartyUserId());
                transaction.setEntryType("COUPON_REWARD");
                transaction.setAmount(reward);
                transaction.setBalanceAfter(targetAccount == null ? 0 : targetAccount.getBalance());
                transaction.setBizType("USER_COUPON");
                transaction.setBizId(coupon.getId());
                transaction.setGroupNo(groupNo);
                transaction.setRemark("卡券完成奖励");
                pointTransactionMapper.insert(transaction);
            }
        } else {
            int penalty = pointsCost * 40 / 100;
            targetAccount = lockAccount(coupon.getCounterpartyUserId(), spaceId);
            int targetBalance = targetAccount == null || targetAccount.getBalance() == null
                    ? 0 : targetAccount.getBalance();
            int actualPenalty = Math.min(penalty, targetBalance);

            if (actualPenalty > 0) {
                if (pointAccountMapper.deductPenalty(
                        coupon.getCounterpartyUserId(), spaceId, actualPenalty) == 0) {
                    throw new BizException(ErrorCode.INTERNAL, "扣除未完成惩罚失败");
                }
                if (pointAccountMapper.addEarned(userId, spaceId, actualPenalty) == 0) {
                    throw new BizException(ErrorCode.INTERNAL, "写入未完成补偿失败");
                }

                targetAccount = findAccount(coupon.getCounterpartyUserId(), spaceId);
                ownerAccount = findAccount(userId, spaceId);

                PointTransaction penaltyTx = new PointTransaction();
                penaltyTx.setSpaceId(spaceId);
                penaltyTx.setUserId(coupon.getCounterpartyUserId());
                penaltyTx.setEntryType("COUPON_PENALTY");
                penaltyTx.setAmount(-actualPenalty);
                penaltyTx.setBalanceAfter(targetAccount == null ? 0 : targetAccount.getBalance());
                penaltyTx.setBizType("USER_COUPON");
                penaltyTx.setBizId(coupon.getId());
                penaltyTx.setGroupNo(groupNo);
                penaltyTx.setRemark("卡券未完成扣分");
                pointTransactionMapper.insert(penaltyTx);

                PointTransaction compensationTx = new PointTransaction();
                compensationTx.setSpaceId(spaceId);
                compensationTx.setUserId(userId);
                compensationTx.setEntryType("COUPON_COMPENSATION");
                compensationTx.setAmount(actualPenalty);
                compensationTx.setBalanceAfter(ownerAccount == null ? 0 : ownerAccount.getBalance());
                compensationTx.setBizType("USER_COUPON");
                compensationTx.setBizId(coupon.getId());
                compensationTx.setGroupNo(groupNo);
                compensationTx.setRemark("卡券未完成补偿");
                pointTransactionMapper.insert(compensationTx);
            }
        }

        coupon.setStatus(finalStatus);
        coupon.setCompletionResult(completionResult);
        coupon.setCompletedAt(now);
        coupon.setSettledAt(now);
        coupon.setSettlementGroupNo(groupNo);
        coupon.setUpdatedAt(now);

        String resultText = completed ? "卡券已完成，奖励已结算" : "卡券未完成，已按规则结算";
        createNotification(spaceId, coupon.getCounterpartyUserId(), "COUPON_SETTLED",
                "卡券结算完成", resultText, "USER_COUPON", coupon.getId(), now);
        createNotification(spaceId, coupon.getOwnerUserId(), "COUPON_SETTLED",
                "卡券结算完成", resultText, "USER_COUPON", coupon.getId(), now);

        return toRedeemedCouponVO(coupon, userId);
    }

    private PointAccount getOrCreateAccount(Long userId, Long spaceId) {
        PointAccount account = findAccount(userId, spaceId);
        if (account != null) {
            return account;
        }
        PointAccount created = new PointAccount();
        created.setUserId(userId);
        created.setSpaceId(spaceId);
        created.setBalance(0);
        created.setTotalEarned(0L);
        created.setTotalSpent(0L);
        created.setVersion(0);
        created.setCreatedAt(LocalDateTime.now(ZONE));
        created.setUpdatedAt(LocalDateTime.now(ZONE));
        try {
            pointAccountMapper.insert(created);
        } catch (DuplicateKeyException ignored) {
            // 并发创建时以已存在的账户为准
        }
        return findAccount(userId, spaceId);
    }

    private PointAccount findAccount(Long userId, Long spaceId) {
        return pointAccountMapper.selectOne(
                new LambdaQueryWrapper<PointAccount>()
                        .eq(PointAccount::getUserId, userId)
                        .eq(PointAccount::getSpaceId, spaceId));
    }

    private PointAccount lockAccount(Long userId, Long spaceId) {
        return pointAccountMapper.selectOne(
                new LambdaQueryWrapper<PointAccount>()
                        .eq(PointAccount::getUserId, userId)
                        .eq(PointAccount::getSpaceId, spaceId)
                        .last("FOR UPDATE"));
    }

    /**
     * 分页查询站内通知。
     */
    public PageResult<NotificationVO> notifications(Long userId, Integer page, Integer size) {
        Long spaceId = spaceService.requireSpaceId(userId);
        int pageNo = PageUtils.normalizePage(page);
        int pageSize = PageUtils.normalizeSize(size);

        Page<Notification> result = notificationMapper.selectPage(
                new Page<>(pageNo, pageSize),
                new LambdaQueryWrapper<Notification>()
                        .eq(Notification::getSpaceId, spaceId)
                        .eq(Notification::getRecipientUserId, userId)
                        .le(Notification::getScheduledAt, LocalDateTime.now(ZONE))
                        .ne(Notification::getStatus, "CANCELLED")
                        .orderByDesc(Notification::getCreatedAt)
                        .orderByDesc(Notification::getId));

        List<NotificationVO> records = result.getRecords().stream()
                .map(this::toNotificationVO)
                .toList();
        return PageResult.of(records, result.getTotal(), pageNo, pageSize);
    }

    private NotificationVO toNotificationVO(Notification notification) {
        NotificationVO vo = new NotificationVO();
        vo.setId(notification.getId());
        vo.setType(notification.getType());
        vo.setTitle(notification.getTitle());
        vo.setContent(notification.getContent());
        vo.setBizType(notification.getBizType());
        vo.setBizId(notification.getBizId());
        vo.setStatus(notification.getStatus());
        vo.setScheduledAt(notification.getScheduledAt());
        vo.setReadAt(notification.getReadAt());
        vo.setCreatedAt(notification.getCreatedAt());
        return vo;
    }

    private void createNotification(Long spaceId, Long recipientUserId, String type,
                                    String title, String content, String bizType,
                                    Long bizId, LocalDateTime scheduledAt) {
        if (recipientUserId == null || scheduledAt == null) {
            return;
        }
        Notification notification = new Notification();
        notification.setSpaceId(spaceId);
        notification.setRecipientUserId(recipientUserId);
        notification.setType(type);
        notification.setTitle(title);
        notification.setContent(content);
        notification.setBizType(bizType);
        notification.setBizId(bizId);
        notification.setStatus("PENDING");
        notification.setScheduledAt(scheduledAt);
        notification.setCreatedAt(LocalDateTime.now(ZONE));
        notificationMapper.insert(notification);

        // 到点通知在事务提交后立即投递，未来通知交给定时扫描
        if (!scheduledAt.isAfter(LocalDateTime.now(ZONE))) {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(
                        new TransactionSynchronization() {
                            @Override
                            public void afterCommit() {
                                notificationScheduler.dispatchNow(notification.getId());
                            }
                        });
            } else {
                notificationScheduler.dispatchNow(notification.getId());
            }
        }
    }

    /**
     * 保存微信订阅消息授权。
     *
     * <p>只记录用户点击“允许”的模板；每次授权只允许发送一次。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void subscribe(Long userId, List<String> templateIds) {
        spaceService.requireSpaceId(userId);
        LocalDateTime now = LocalDateTime.now(ZONE);
        for (String templateId : templateIds) {
            if (templateId == null || templateId.isBlank()) {
                continue;
            }
            WechatSubscription subscription = wechatSubscriptionMapper.selectOne(
                    new LambdaQueryWrapper<WechatSubscription>()
                            .eq(WechatSubscription::getUserId, userId)
                            .eq(WechatSubscription::getTemplateId, templateId));
            if (subscription == null) {
                subscription = new WechatSubscription();
                subscription.setUserId(userId);
                subscription.setTemplateId(templateId);
                subscription.setAcceptedAt(now);
                subscription.setCreatedAt(now);
                subscription.setUpdatedAt(now);
                wechatSubscriptionMapper.insert(subscription);
            } else {
                subscription.setAcceptedAt(now);
                subscription.setUsedAt(null);
                subscription.setUpdatedAt(now);
                wechatSubscriptionMapper.updateById(subscription);
            }
        }
    }

    /**
     * 把一条站内通知标记为已读。
     */
    public void readNotification(Long userId, Long notificationId) {
        Long spaceId = spaceService.requireSpaceId(userId);
        int updated = notificationMapper.update(null,
                new LambdaUpdateWrapper<Notification>()
                        .eq(Notification::getId, notificationId)
                        .eq(Notification::getSpaceId, spaceId)
                        .eq(Notification::getRecipientUserId, userId)
                        .set(Notification::getStatus, "READ")
                        .set(Notification::getReadAt, LocalDateTime.now(ZONE)));
        if (updated == 0) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
    }

    /**
     * 校验路径参数只允许 COOK / WASH。
     */
    private void validateActionType(String actionType) {
        if (!"COOK".equals(actionType) && !"WASH".equals(actionType)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "actionType 只能是 COOK 或 WASH");
        }
    }
}

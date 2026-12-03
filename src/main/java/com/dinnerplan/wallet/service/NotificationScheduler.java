package com.dinnerplan.wallet.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dinnerplan.wallet.mapper.NotificationMapper;
import com.dinnerplan.wallet.model.Notification;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 数据库通知扫描器。
 *
 * <p>实时通知由业务事务提交后直接调用 {@link #dispatchNow(Long)}；
 * 定时扫描只负责补发未来到点和即时发送失败的 PENDING 通知。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationScheduler {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final int BATCH_SIZE = 100;

    private final NotificationMapper notificationMapper;
    private final WeChatSubscribeService weChatSubscribeService;

    @Scheduled(fixedDelay = 5_000, initialDelay = 60_000)
    public void deliverDueNotifications() {
        LocalDateTime now = LocalDateTime.now(ZONE);
        try {
            List<Notification> due = notificationMapper.selectList(
                    new LambdaQueryWrapper<Notification>()
                            .eq(Notification::getStatus, "PENDING")
                            .le(Notification::getScheduledAt, now)
                            .orderByAsc(Notification::getScheduledAt)
                            .last("LIMIT " + BATCH_SIZE));
            for (Notification notification : due) {
                dispatchNow(notification.getId());
            }
        } catch (Exception ex) {
            log.warn("扫描延迟通知失败", ex);
        }
    }

    /**
     * 立即投递一条到点通知，业务事务提交后可以调用。
     */
    public void dispatchNow(Long notificationId) {
        Notification notification = notificationMapper.selectById(notificationId);
        if (notification == null
                || !"PENDING".equals(notification.getStatus())
                || notification.getScheduledAt() == null
                || notification.getScheduledAt().isAfter(LocalDateTime.now(ZONE))) {
            return;
        }

        // 这里是站内通知到点；微信失败不阻断站内通知
        try {
            weChatSubscribeService.send(notification);
        } catch (Exception ex) {
            log.warn("发送微信通知失败: notificationId={}", notificationId, ex);
        }

        int updated = notificationMapper.update(null,
                new LambdaUpdateWrapper<Notification>()
                        .eq(Notification::getId, notificationId)
                        .eq(Notification::getStatus, "PENDING")
                        .set(Notification::getStatus, "SENT")
                        .set(Notification::getSentAt, LocalDateTime.now(ZONE)));
        if (updated > 0) {
            log.info("站内通知已投递: id={}, type={}, recipient={}",
                    notification.getId(), notification.getType(),
                    notification.getRecipientUserId());
        }
    }
}

package com.dinnerplan.upload.service;

import com.dinnerplan.common.error.BizException;
import com.dinnerplan.common.error.ErrorCode;
import com.dinnerplan.upload.config.UploadProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import java.util.UUID;

/**
 * 菜品封面本地存储。
 *
 * <p>文件落在 {@code app.upload.dir}，数据库只保存公开相对路径。
 * 图片会重新编码为 JPEG，既压缩体积，也去掉原图元数据。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CoverStorageService {

    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;

    private final UploadProperties properties;

    public String storeRecipeCover(Long spaceId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请选择要上传的图片");
        }
        if (file.getSize() > properties.getMaxBytes()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "图片不能超过 5MB");
        }
        String contentType = file.getContentType();
        if (contentType != null && !ALLOWED_TYPES.contains(contentType.toLowerCase())) {
            throw new BizException(ErrorCode.INVALID_PARAM, "只支持 JPG 或 PNG 图片");
        }

        BufferedImage source;
        try (InputStream input = file.getInputStream()) {
            source = ImageIO.read(input);
        } catch (IOException ex) {
            throw new BizException(ErrorCode.INVALID_PARAM, "图片读取失败");
        }
        if (source == null || source.getWidth() <= 0 || source.getHeight() <= 0) {
            throw new BizException(ErrorCode.INVALID_PARAM, "文件不是有效图片");
        }
        if (source.getWidth() > 10000 || source.getHeight() > 10000) {
            throw new BizException(ErrorCode.INVALID_PARAM, "图片尺寸过大");
        }

        BufferedImage rendered = render(source, properties.getMaxDimension());
        byte[] bytes;
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!ImageIO.write(rendered, "jpg", output)) {
                throw new BizException(ErrorCode.INVALID_PARAM, "图片处理失败");
            }
            bytes = output.toByteArray();
        } catch (IOException ex) {
            throw new BizException(ErrorCode.INVALID_PARAM, "图片处理失败");
        }

        String date = LocalDate.now().format(DATE_FORMAT);
        String filename = UUID.randomUUID().toString().replace("-", "") + ".jpg";
        Path root = uploadRoot();
        Path target = root.resolve("recipes")
                .resolve(String.valueOf(spaceId))
                .resolve(date)
                .resolve(filename)
                .normalize();
        if (!target.startsWith(root)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "图片路径不合法");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException ex) {
            log.error("保存菜品封面失败: spaceId={}", spaceId, ex);
            throw new BizException(ErrorCode.INTERNAL, "图片保存失败");
        }

        String url = publicPrefix() + "/recipes/" + spaceId + "/" + date + "/" + filename;
        log.info("上传菜品封面: spaceId={}, bytes={}, url={}", spaceId, bytes.length, url);
        return url;
    }

    /**
     * 保存用户头像，路径与菜谱封面临时共用上传目录。
     */
    public String storeAvatar(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请选择要上传的头像");
        }
        if (file.getSize() > properties.getMaxBytes()) {
            throw new BizException(ErrorCode.INVALID_PARAM, "头像不能超过 5MB");
        }
        String contentType = file.getContentType();
        if (contentType != null && !ALLOWED_TYPES.contains(contentType.toLowerCase())) {
            throw new BizException(ErrorCode.INVALID_PARAM, "只支持 JPG 或 PNG 图片");
        }

        BufferedImage source;
        try (InputStream input = file.getInputStream()) {
            source = ImageIO.read(input);
        } catch (IOException ex) {
            throw new BizException(ErrorCode.INVALID_PARAM, "头像读取失败");
        }
        if (source == null || source.getWidth() <= 0 || source.getHeight() <= 0) {
            throw new BizException(ErrorCode.INVALID_PARAM, "文件不是有效图片");
        }
        if (source.getWidth() > 10000 || source.getHeight() > 10000) {
            throw new BizException(ErrorCode.INVALID_PARAM, "头像尺寸过大");
        }

        BufferedImage rendered = render(source, properties.getMaxDimension());
        byte[] bytes;
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!ImageIO.write(rendered, "jpg", output)) {
                throw new BizException(ErrorCode.INVALID_PARAM, "头像处理失败");
            }
            bytes = output.toByteArray();
        } catch (IOException ex) {
            throw new BizException(ErrorCode.INVALID_PARAM, "头像处理失败");
        }

        String date = LocalDate.now().format(DATE_FORMAT);
        String filename = UUID.randomUUID().toString().replace("-", "") + ".jpg";
        Path root = uploadRoot();
        Path target = root.resolve("avatars")
                .resolve(String.valueOf(userId))
                .resolve(date)
                .resolve(filename)
                .normalize();
        if (!target.startsWith(root)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "头像路径不合法");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException ex) {
            log.error("保存用户头像失败: userId={}", userId, ex);
            throw new BizException(ErrorCode.INTERNAL, "头像保存失败");
        }

        String url = publicPrefix() + "/avatars/" + userId + "/" + date + "/" + filename;
        log.info("上传用户头像: userId={}, bytes={}, url={}", userId, bytes.length, url);
        return url;
    }

    public String validateRecipeImage(Long spaceId, String imageUrl) {        if (imageUrl == null || imageUrl.isBlank()) {
            return null;
        }
        String value = imageUrl.trim();
        String prefix = publicPrefix() + "/recipes/" + spaceId + "/";
        if (!value.startsWith(prefix)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "图片地址不合法，请重新上传");
        }
        return value;
    }

    public void deleteAfterCommit(Long spaceId, String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteQuietly(spaceId, imageUrl);
                }
            });
        } else {
            deleteQuietly(spaceId, imageUrl);
        }
    }

    private void deleteQuietly(Long spaceId, String imageUrl) {
        String prefix = publicPrefix() + "/recipes/" + spaceId + "/";
        if (!imageUrl.startsWith(prefix)) {
            return;
        }
        try {
            String relative = imageUrl.substring(publicPrefix().length() + 1);
            Path root = uploadRoot();
            Path target = root.resolve(relative).normalize();
            if (target.startsWith(root)) {
                Files.deleteIfExists(target);
            }
        } catch (Exception ex) {
            log.warn("删除旧菜品封面失败: spaceId={}, url={}", spaceId, imageUrl, ex);
        }
    }

    private BufferedImage render(BufferedImage source, int maxDimension) {
        int width = source.getWidth();
        int height = source.getHeight();
        double scale = Math.min(1.0, (double) maxDimension / Math.max(width, height));
        int targetWidth = Math.max(1, (int) Math.round(width * scale));
        int targetHeight = Math.max(1, (int) Math.round(height * scale));

        BufferedImage target = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, targetWidth, targetHeight);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    private Path uploadRoot() {
        return Paths.get(properties.getDir()).toAbsolutePath().normalize();
    }

    private String publicPrefix() {
        String prefix = properties.getPublicPrefix() == null
                ? "/uploads" : properties.getPublicPrefix().trim();
        while (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        return prefix.isEmpty() ? "/uploads" : prefix;
    }
}

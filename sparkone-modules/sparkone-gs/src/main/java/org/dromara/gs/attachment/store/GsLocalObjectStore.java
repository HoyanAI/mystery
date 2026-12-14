package org.dromara.gs.attachment.store;

import org.dromara.common.core.exception.ServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 本地磁盘实现，仅开发与测试环境（{@code gs.storage.mode=local}）使用。
 * <p>
 * 目录：{@code <dir>/parts/<uploadId>/<n>} 存分片，{@code <n>.etag} 存分片的 MD5；{@code <dir>/objects/<key>} 存合并后的对象。
 * 路径只用服务生成的编号拼接：对象键只允许字母、数字、下划线、连字符、点和斜杠，且不含 {@code ..} 段；
 * uploadId 必须是 32 位十六进制；分片号必须是 1 到 10000 的整数。不使用用户给的文件名。
 *
 * @author jin
 */
@Component
@ConditionalOnProperty(name = "gs.storage.mode", havingValue = "local")
public class GsLocalObjectStore implements GsObjectStore {

    static final Pattern KEY = Pattern.compile("[A-Za-z0-9_\\-]+(?:[./][A-Za-z0-9_\\-]+)*");
    static final Pattern UPLOAD_ID = Pattern.compile("[0-9a-f]{32}");
    static final int MAX_PART_NUMBER = 10000;

    private final Path root;

    public GsLocalObjectStore(
        @Value("${gs.storage.local-dir:${user.home}/.mystery/oss-local}") String localDir) {
        this.root = Path.of(localDir).toAbsolutePath().normalize();
    }

    @Override
    public String mode() {
        return "local";
    }

    @Override
    public String initiate(String key, String contentType) {
        objectPath(key);
        String uploadId = UUID.randomUUID().toString().replace("-", "");
        try {
            Files.createDirectories(partDir(uploadId));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return uploadId;
    }

    @Override
    public String presignPart(String key, String uploadId, int partNumber, Duration ttl) {
        return null;
    }

    /**
     * 写入一个分片，最多读 maxBytes 字节，超出则删除已写内容并报错。返回分片的 MD5（十六进制小写，作 ETag）
     */
    public String putPart(String uploadId, int partNumber, InputStream in, long maxBytes) {
        Path dir = partDir(uploadId);
        Path target = partFile(dir, partNumber);
        if (!Files.isDirectory(dir)) {
            throw new ServiceException("上传已失效，请重新开始");
        }
        Path tmp = dir.resolve(partNumber + ".tmp");
        try {
            MessageDigest md5 = MessageDigest.getInstance("MD5");
            long total = 0;
            try (OutputStream out = Files.newOutputStream(tmp)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > maxBytes) {
                        throw new ServiceException("分片超过大小上限");
                    }
                    md5.update(buf, 0, n);
                    out.write(buf, 0, n);
                }
            }
            if (total == 0) {
                throw new ServiceException("分片内容为空");
            }
            String etag = HexFormat.of().formatHex(md5.digest());
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            Files.writeString(dir.resolve(partNumber + ".etag"), etag, StandardCharsets.US_ASCII);
            return etag;
        } catch (IOException | java.security.NoSuchAlgorithmException e) {
            throw new UncheckedIOException(new IOException("写入分片失败", e));
        } finally {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // 临时文件清理失败不影响结果
            }
        }
    }

    @Override
    public List<StoredPart> listParts(String key, String uploadId) {
        Path dir = partDir(uploadId);
        List<StoredPart> parts = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return parts;
        }
        try (Stream<Path> files = Files.list(dir)) {
            for (Path p : (Iterable<Path>) files::iterator) {
                String name = p.getFileName().toString();
                if (!name.matches("[0-9]{1,5}")) {
                    continue;
                }
                int n = Integer.parseInt(name);
                Path etagFile = dir.resolve(n + ".etag");
                if (n < 1 || n > MAX_PART_NUMBER || !Files.exists(etagFile)) {
                    continue;
                }
                parts.add(new StoredPart(n, Files.readString(etagFile, StandardCharsets.US_ASCII).trim(), Files.size(p)));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        parts.sort(Comparator.comparingInt(StoredPart::partNumber));
        return parts;
    }

    @Override
    public void complete(String key, String uploadId, List<StoredPart> parts) {
        Path dir = partDir(uploadId);
        Path target = objectPath(key);
        List<StoredPart> have = listParts(key, uploadId);
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            try (OutputStream out = Files.newOutputStream(tmp)) {
                for (StoredPart want : parts.stream().sorted(Comparator.comparingInt(StoredPart::partNumber)).toList()) {
                    StoredPart actual = have.stream().filter(h -> h.partNumber() == want.partNumber()).findFirst()
                        .orElseThrow(() -> new ServiceException("缺少分片 " + want.partNumber()));
                    if (!actual.etag().equals(want.etag())) {
                        throw new ServiceException("分片 " + want.partNumber() + " 校验不一致，请重传");
                    }
                    Files.copy(partFile(dir, want.partNumber()), out);
                }
            } catch (RuntimeException e) {
                Files.deleteIfExists(tmp);
                throw e;
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        deleteTree(dir);
    }

    @Override
    public void abort(String key, String uploadId) {
        deleteTree(partDir(uploadId));
    }

    @Override
    public byte[] readHead(String key, int length) {
        try (InputStream in = Files.newInputStream(objectPath(key))) {
            return in.readNBytes(length);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public String presignDownload(String key, Duration ttl) {
        return null;
    }

    @Override
    public void put(String key, InputStream in, long size, String contentType) {
        Path target = objectPath(key);
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.createDirectories(target.getParent());
            try (OutputStream out = Files.newOutputStream(tmp)) {
                long total = in.transferTo(out);
                if (total != size) {
                    throw new ServiceException("文件上传不完整，请重试");
                }
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // 临时文件清理失败不影响结果
            }
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(objectPath(key));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public boolean exists(String key) {
        return existingObject(key) != null;
    }

    @Override
    public boolean isUploadGone(RuntimeException e) {
        return false;
    }

    /**
     * 对象文件路径（用于内容接口输出），对象不存在时返回 null
     */
    public Path existingObject(String key) {
        Path p = objectPath(key);
        return Files.isRegularFile(p) ? p : null;
    }

    Path objectPath(String key) {
        if (key == null || !KEY.matcher(key).matches() || key.contains("..")) {
            throw new ServiceException("非法的存储路径");
        }
        return within(root.resolve("objects"), key);
    }

    Path partDir(String uploadId) {
        if (uploadId == null || !UPLOAD_ID.matcher(uploadId).matches()) {
            throw new ServiceException("非法的上传编号");
        }
        return within(root.resolve("parts"), uploadId);
    }

    Path partFile(Path dir, int partNumber) {
        if (partNumber < 1 || partNumber > MAX_PART_NUMBER) {
            throw new ServiceException("分片号不合法");
        }
        return dir.resolve(String.valueOf(partNumber));
    }

    private static Path within(Path base, String relative) {
        Path resolved = base.resolve(relative).normalize();
        if (!resolved.startsWith(base) || resolved.equals(base)) {
            throw new ServiceException("非法的存储路径");
        }
        return resolved;
    }

    private static void deleteTree(Path dir) {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
                Files.deleteIfExists(p);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

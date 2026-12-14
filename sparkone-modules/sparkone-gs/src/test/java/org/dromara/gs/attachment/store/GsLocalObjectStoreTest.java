package org.dromara.gs.attachment.store;

import org.dromara.common.core.exception.ServiceException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 本地存储：防目录穿越、分片上传与合并
 */
@Tag("dev")
@Tag("prod")
class GsLocalObjectStoreTest {

    @TempDir
    Path dir;

    private GsLocalObjectStore store() {
        return new GsLocalObjectStore(dir.toString());
    }

    @Test
    void rejectsTraversalAndOddKeys() {
        GsLocalObjectStore s = store();
        for (String bad : new String[] {"../x", "a/../../x", "/etc/passwd", "a//b", "a/b/", "a\\b", "..", "a/..", "",
            "a b", "a/./b", "a%2e%2e/b", "gs/000000/1/2/..jpg"}) {
            assertThrows(ServiceException.class, () -> s.objectPath(bad), bad);
        }
        assertThrows(ServiceException.class, () -> s.objectPath(null));
        assertTrue(s.objectPath("gs/000000/1/2/file.jpg").startsWith(dir.toAbsolutePath().normalize()));
    }

    @Test
    void rejectsBadUploadIdAndPartNumber() {
        GsLocalObjectStore s = store();
        for (String bad : new String[] {"../x", "abc", "0".repeat(31) + "G", "0".repeat(33), null}) {
            assertThrows(ServiceException.class, () -> s.partDir(bad), String.valueOf(bad));
        }
        String id = s.initiate("gs/t/1/2/file.png", "image/png");
        assertThrows(ServiceException.class, () -> s.putPart(id, 0, new ByteArrayInputStream(new byte[1]), 10));
        assertThrows(ServiceException.class, () -> s.putPart(id, 10001, new ByteArrayInputStream(new byte[1]), 10));
        assertThrows(ServiceException.class, () -> s.abort("k", "../../etc"));
    }

    @Test
    void uploadListCompleteReadHead() throws Exception {
        GsLocalObjectStore s = store();
        String key = "gs/t1/9/8/file.pdf";
        String id = s.initiate(key, "application/pdf");
        assertTrue(s.listParts(key, id).isEmpty());
        String e2 = s.putPart(id, 2, new ByteArrayInputStream("WORLD".getBytes()), 8);
        String e1 = s.putPart(id, 1, new ByteArrayInputStream("%PDF-".getBytes()), 8);
        List<GsObjectStore.StoredPart> parts = s.listParts(key, id);
        assertEquals(List.of(1, 2), parts.stream().map(GsObjectStore.StoredPart::partNumber).toList());
        assertEquals(e1, parts.get(0).etag());
        assertEquals(5, parts.get(1).size());
        assertNull(s.presignPart(key, id, 1, java.time.Duration.ofMinutes(1)));
        s.complete(key, id, parts);
        assertArrayEquals("%PDF-WORLD".getBytes(), Files.readAllBytes(s.existingObject(key)));
        assertArrayEquals("%PDF".getBytes(), s.readHead(key, 4));
        assertFalse(Files.exists(s.partDir(id)), "合并后分片目录被清理");
        s.delete(key);
        assertNull(s.existingObject(key));
        assertEquals(e2.length(), 32);
    }

    @Test
    void partTooLargeIsRejectedAndNotKept() {
        GsLocalObjectStore s = store();
        String id = s.initiate("gs/t1/9/8/file.png", "image/png");
        assertThrows(ServiceException.class, () -> s.putPart(id, 1, new ByteArrayInputStream(new byte[9]), 8));
        assertTrue(s.listParts("gs/t1/9/8/file.png", id).isEmpty());
        assertThrows(ServiceException.class, () -> s.putPart(id, 1, new ByteArrayInputStream(new byte[0]), 8));
    }

    @Test
    void completeFailsOnMissingOrMismatchedPart() {
        GsLocalObjectStore s = store();
        String key = "gs/t1/9/8/file.png";
        String id = s.initiate(key, "image/png");
        s.putPart(id, 1, new ByteArrayInputStream("a".getBytes()), 8);
        assertThrows(ServiceException.class, () -> s.complete(key, id,
            List.of(new GsObjectStore.StoredPart(1, "bad", 1))));
        assertThrows(ServiceException.class, () -> s.complete(key, id,
            List.of(new GsObjectStore.StoredPart(2, "x", 1))));
        assertNull(s.existingObject(key));
    }

    @Test
    void unknownUploadRejectsPart() {
        GsLocalObjectStore s = store();
        assertThrows(ServiceException.class,
            () -> s.putPart("0".repeat(32), 1, new ByteArrayInputStream(new byte[1]), 8));
    }
}

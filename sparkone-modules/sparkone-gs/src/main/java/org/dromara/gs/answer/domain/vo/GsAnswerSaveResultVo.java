package org.dromara.gs.answer.domain.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 批量保存作答的逐项结果。合法项已保存；clientTime 旧于服务端的项进 skipped（带服务端当前值）；不合法的进 rejected
 *
 * @author jin
 */
@Data
public class GsAnswerSaveResultVo {

    private List<String> saved = new ArrayList<>();
    private List<Skipped> skipped = new ArrayList<>();
    private List<Rejected> rejected = new ArrayList<>();

    @Data
    public static class Skipped {
        private String questionKey;
        /** 服务端当前的作答值（已清空为 null） */
        private Object serverValue;
        private Long serverClientTime;
    }

    @Data
    public static class Rejected {
        private String questionKey;
        private String message;
    }
}

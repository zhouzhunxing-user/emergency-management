package com.jtzn.emergency.duty.support;

import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 通知规则中逗号分隔字段的读写工具。
 */
public final class DutyNoticeCsv {

    private DutyNoticeCsv() {
    }

    /**
     * 拆分为字符串列表。
     *
     * @param csv 逗号分隔文本
     * @return 去空后的列表
     */
    public static List<String> toTextList(String csv) {
        if (!StringUtils.hasText(csv)) {
            return new ArrayList<>();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * 拆分为ID列表。
     *
     * @param csv 逗号分隔文本
     * @return 去空后的ID列表
     */
    public static List<Long> toIdList(String csv) {
        return toTextList(csv).stream()
                .map(text -> {
                    try {
                        return Long.valueOf(text);
                    } catch (NumberFormatException ex) {
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * 合并为逗号分隔文本。
     *
     * @param values 值集合
     * @return 文本，空集合返回 null
     */
    public static String join(Collection<?> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.stream()
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .filter(StringUtils::hasText)
                .distinct()
                .collect(Collectors.joining(","));
    }
}

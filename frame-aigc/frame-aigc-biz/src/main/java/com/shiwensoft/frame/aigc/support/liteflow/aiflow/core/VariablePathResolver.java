package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.core.bean.BeanPath;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 变量属性路径解析器
 * <p>
 * 支持按点路径从 Map（含 Hutool JSONObject）、List / 数组、Java Bean 中逐段读取属性值，
 * 用于 inputParams 形如 nodeId.result[0].a 的多级映射和 End 模板 ${变量.属性} / ${变量[0]} 访问。
 *
 * @author frame
 * @date 2026/06/13
 */
@Slf4j
public final class VariablePathResolver {

    private VariablePathResolver() {
    }

    /**
     * 按属性路径逐段读取属性值
     *
     * @param target 目标对象
     * @param path   属性路径，例如 a.b、a[0].b
     * @return 属性值，任一中间值为空或下标越界时返回 null；path 为空时返回 target 本身
     */
    public static Object readPath(Object target, String path) {
        if (Objects.isNull(target) || StrUtil.isBlank(path)) {
            return target;
        }
        Object current = target;
        for (String segment : BeanPath.create(path).getPatternParts()) {
            current = readProperty(current, segment);
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    /**
     * 判断 Map / List 属性路径是否存在，即使最终值为 {@code null} 也视为存在。
     *
     * @param target 目标对象
     * @param path   属性路径，例如 a.b、a[0].b
     * @return 路径存在返回 true；List 下标越界或非数字视为不存在
     */
    public static boolean hasPath(Object target, String path) {
        if (target == null || StrUtil.isBlank(path)) {
            return target != null;
        }
        Object current = target;
        for (String segment : BeanPath.create(path).getPatternParts()) {
            if (current instanceof List<?> list) {
                int index = NumberUtil.isInteger(segment) ? Integer.parseInt(segment) : -1;
                if (index < 0 || index >= list.size()) {
                    return false;
                }
                current = list.get(index);
                continue;
            }
            if (!(current instanceof Map<?, ?> map) || !map.containsKey(segment)) {
                return false;
            }
            current = map.get(segment);
        }
        return true;
    }

    /**
     * 读取单个属性，Map（含 Hutool JSONObject）按键读取，List / 数组下标与 Java Bean 交给 {@link BeanUtil#getProperty}
     *
     * @param target 目标对象
     * @param name   属性名
     * @return 属性值，无法读取时返回 null
     */
    public static Object readProperty(Object target, String name) {
        if (target == null || StrUtil.isBlank(name)) {
            return null;
        }
        if (target instanceof Map<?, ?> map) {
            return map.get(name);
        }
        try {
            return BeanUtil.getProperty(target, name);
        }
        catch (Exception e) {
            // 属性不存在或 getter 异常时降级返回 null，便于通过日志定位映射失效原因
            log.debug("读取 Bean 属性 [{}] 失败，降级返回 null: {}", name, e.getMessage());
            return null;
        }
    }

}

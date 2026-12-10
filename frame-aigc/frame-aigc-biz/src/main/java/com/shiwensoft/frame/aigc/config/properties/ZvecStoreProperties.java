package com.shiwensoft.frame.aigc.config.properties;

import lombok.Data;

/**
 * 本地 Zvec 向量库存储配置。
 * <p>
 * 用于在系统未显式配置外部向量数据库时，指定 Zvec
 * 的本地持久化目录位置，确保零配置场景下的向量能力仍可用。
 *
 * @author frame
 * @date 2026/4/20
 */
@Data
public class ZvecStoreProperties {

    /**
     * Zvec 本地持久化目录路径。
     */
    private String uri = ".zvec";

}

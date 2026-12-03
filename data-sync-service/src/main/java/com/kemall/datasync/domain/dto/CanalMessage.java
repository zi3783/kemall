package com.kemall.datasync.domain.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Canal 投递到 Kafka 的消息体。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class CanalMessage {

    private Long id;

    /** 数据库名 */
    @JsonProperty("database")
    private String databaseName;

    /** 表名 */
    @JsonProperty("table")
    private String tableName;

    /** INSERT / UPDATE / DELETE */
    private String type;

    private Boolean isDdl;

    private List<String> pkNames;

    /** 变更后数据（DELETE 时为旧行） */
    private List<Map<String, Object>> data;

    /** 变更前数据 */
    private List<Map<String, Object>> old;

    private Long ts;

    private String sql;
}

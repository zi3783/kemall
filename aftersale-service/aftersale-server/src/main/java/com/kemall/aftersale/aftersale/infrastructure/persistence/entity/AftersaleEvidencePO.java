package com.kemall.aftersale.aftersale.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 售后凭证持久化对象（aftersale_evidence）。
 *
 * <p>表无 updated_at 列，不继承 BasePO；id 与 createdAt 手动填充。</p>
 */
@Data
@TableName("aftersale_evidence")
public class AftersaleEvidencePO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    private Long aftersaleItemId;

    /** 1图片 2视频 */
    private Integer mediaType;

    private String fileUrl;

    private String fileName;

    private Long fileSize;

    private Integer sortOrder;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}

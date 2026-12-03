package com.charitychain.file.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.charitychain.file.entity.FileAttachment;

/**
 * 文件附件 Mapper。基础 CRUD 继承 BaseMapper；文件查询只按主键，
 * 不需要额外 SQL（索引 idx_file_biz 供后续按业务批量查）。
 */
public interface FileAttachmentMapper extends BaseMapper<FileAttachment> {
}

package com.charitychain.audit.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.charitychain.audit.entity.OperationLog;

/**
 * 操作日志 Mapper。只有 insert 与 selectPage 两类操作——
 * 审计记录不可修改、不可删除，因此不暴露任何 update/delete 方法。
 */
public interface OperationLogMapper extends BaseMapper<OperationLog> {
}

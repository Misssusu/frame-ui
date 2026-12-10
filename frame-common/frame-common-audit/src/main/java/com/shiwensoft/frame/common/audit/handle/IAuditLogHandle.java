package com.shiwensoft.frame.common.audit.handle;

import com.shiwensoft.frame.admin.api.entity.SysAuditLog;
import com.shiwensoft.frame.common.audit.annotation.Audit;
import org.javers.core.Changes;

import java.util.List;

/**
 * @author frame
 * @date 2023/2/26
 *
 * 审计日志处理器
 */
public interface IAuditLogHandle {

	void handle(Audit audit, Changes changes);

	void asyncSend(List<SysAuditLog> auditLogList);

}

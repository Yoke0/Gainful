import { apiGet } from '../api.js';
import { escapeHtml, formatBytes, formatDuration, icon } from '../ui.js';

export const title = '系统状态';

function envLabel(env) {
  if (env === 'production') return '生产环境';
  if (env === 'development') return '开发环境';
  return env;
}

function rateLabel(limit, windowSeconds) {
  if (!limit) return '未配置';
  const window = Number(windowSeconds) || 60;
  if (window === 60) return limit + ' 次 / 分钟';
  if (window === 3600) return limit + ' 次 / 小时';
  return limit + ' 次 / ' + formatDuration(window);
}

export async function render(container, ctx) {
  const info = await apiGet('/api/admin/system', null, ctx.signal);
  const scopeRows = [
    ['用户与账户', '查看 · 筛选 · 撤销会话'],
    ['在线会话', '查看 · 撤销单个会话'],
    ['交易数据', '仅聚合查看'],
    ['邮件队列', '只读'],
    ['审计日志', '只读'],
    ['管理员', '只读'],
    ['不在范围', '导出 · 交易明细 · 多管理员 / RBAC / MFA'],
  ];
  let scopeHtml = '';
  scopeRows.forEach((row) => {
    scopeHtml += '<div class="detail-row"><span class="key">' + escapeHtml(row[0]) + '</span><span class="val">' + escapeHtml(row[1]) + '</span></div>';
  });

  container.innerHTML =
    '<div class="page-head"><div><h1>系统状态</h1><p>查看当前运行环境、关键限制与项目结构。敏感配置只展示非密钥信息，用户联系方式由服务端脱敏。</p></div>' +
    '<div class="page-actions"><button class="btn btn-primary" type="button" data-refresh-system>' + icon('refresh', 16) + '刷新</button></div></div>' +
    '<div class="mini-stats">' +
      '<div class="card mini-stat"><div class="mini-label">运行环境</div><div class="mini-value green">' + escapeHtml(envLabel(info.environment)) + '</div><div class="mini-hint">APP_ENV=' + escapeHtml(info.environment) + '</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">服务版本</div><div class="mini-value gold">v' + escapeHtml(info.version) + '</div><div class="mini-hint">Gainful Ktor Server</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">管理台模式</div><div class="mini-value">邮箱白名单</div><div class="mini-hint">环境变量 ADMIN_EMAILS</div></div>' +
    '</div>' +
    '<div class="two-col">' +
      '<section class="card"><div class="card-head"><div><h3 class="card-title">运行配置</h3><p class="card-sub">当前服务实例的非敏感配置</p></div><span class="badge badge-green">' + escapeHtml(envLabel(info.environment)) + '</span></div>' +
        '<div class="card-body"><div class="detail-list">' +
          '<div class="detail-row"><span class="key">数据库驱动</span><span class="val">' + escapeHtml(info.dbDriver) + '</span></div>' +
          '<div class="detail-row"><span class="key">邮件提供方</span><span class="val">' + escapeHtml(info.emailProvider) + '</span></div>' +
          '<div class="detail-row"><span class="key">同步推送</span><span class="val">' + escapeHtml(info.syncPushEnabled ? '已开启' : '未开启') + '</span></div>' +
          '<div class="detail-row"><span class="key">管理台地址</span><span class="val">/admin/</span></div>' +
          '<div class="detail-row"><span class="key">管理接口前缀</span><span class="val">/api/admin</span></div>' +
          '<div class="detail-row"><span class="key">管理员模式</span><span class="val">' + escapeHtml(info.adminMode === 'single_allowlist' ? '邮箱白名单' : info.adminMode) + '</span></div>' +
        '</div></div></section>' +
      '<section class="card"><div class="card-head"><div><h3 class="card-title">安全与限制</h3><p class="card-sub">沿用现有认证、限流与上传策略</p></div><span class="badge badge-muted no-dot">仅展示非密钥信息</span></div>' +
        '<div class="card-body"><div class="detail-list">' +
          '<div class="detail-row"><span class="key">访问令牌有效期</span><span class="val">' + escapeHtml(formatDuration(info.accessTtlSeconds)) + '</span></div>' +
          '<div class="detail-row"><span class="key">刷新令牌有效期</span><span class="val">' + escapeHtml(formatDuration(info.refreshTtlSeconds)) + '</span></div>' +
          '<div class="detail-row"><span class="key">API 限流</span><span class="val">' + escapeHtml(rateLabel(info.apiRateLimit, info.apiRateLimitWindowSeconds)) + '</span></div>' +
          '<div class="detail-row"><span class="key">JSON 请求体上限</span><span class="val">' + escapeHtml(formatBytes(info.jsonBodyMaxBytes)) + '</span></div>' +
          '<div class="detail-row"><span class="key">头像文件上限</span><span class="val">' + escapeHtml(formatBytes(info.avatarMaxBytes)) + '</span></div>' +
          '<div class="detail-row"><span class="key">管理员模式</span><span class="val">邮箱白名单</span></div>' +
          '<div class="detail-row"><span class="key">MFA</span><span class="val">后续版本</span></div>' +
        '</div></div></section>' +
    '</div>' +
    '<section class="card spaced-top"><div class="card-head"><div><h3 class="card-title">管理台范围</h3><p class="card-sub">首版已覆盖的管理动作</p></div><span class="pill">只读信息</span></div>' +
      '<div class="card-body"><div class="detail-list">' + scopeHtml + '</div></div></section>' +
    '<p class="muted note-text">健康检查只有存活状态，不提供延迟、在线率或可用性百分比；管理台不展示编造的运行指标。</p>';

  container.addEventListener('click', (event) => {
    if (event.target.closest('[data-refresh-system]')) ctx.refresh();
  }, { signal: ctx.signal });
}

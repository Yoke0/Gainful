import { apiGet } from '../api.js';
import { avatar, escapeHtml, icon } from '../ui.js';

export const title = '管理员';

export async function render(container, ctx) {
  const me = await apiGet('/api/admin/me', null, ctx.signal);
  const name = me.nickname || me.username;

  const scopeRows = [
    ['管理员来源', '环境变量 ADMIN_EMAILS 白名单'],
    ['角色模型', '仅白名单放行，无 RBAC'],
    ['管理员邀请', '后续版本'],
    ['停用 / 启用管理员', '后续版本'],
    ['MFA', '后续版本，首版建议配合内网 / VPN 使用'],
    ['安全策略开关', '后续版本'],
  ];
  let scopeHtml = '';
  scopeRows.forEach((row) => {
    scopeHtml += '<div class="detail-row"><span class="key">' + escapeHtml(row[0]) + '</span><span class="val">' + escapeHtml(row[1]) + '</span></div>';
  });

  const futureRows = [
    ['users', '多管理员与 RBAC', '管理员表、角色与权限矩阵；当前阶段使用环境变量邮箱白名单。'],
    ['shield', '邀请、停用与角色变更', '需要管理员表、邀请 token、邮件模板与接受邀请流程。'],
    ['key', 'MFA / Passkey', '需要绑定、登录挑战、恢复码与重置审计。'],
    ['activity', '审批流与策略开关', '当前没有策略持久化与强制逻辑，首版通过部署配置控制。'],
    ['lock', '交易明细受控查询', '当前只做聚合；后续如要处理申诉，再按 ID 查询并写审计。'],
  ];
  let futureHtml = '';
  futureRows.forEach((row) => {
    futureHtml += '<div class="timeline-item"><div class="timeline-icon">' + icon(row[0], 15) + '</div><div class="timeline-main"><div class="timeline-title">' + escapeHtml(row[1]) + '</div><div class="timeline-desc">' + escapeHtml(row[2]) + '</div></div></div>';
  });

  container.innerHTML =
    '<div class="page-head"><div><h1>管理员</h1><p>首版采用邮箱白名单模式；多管理员管理、角色、邀请与 MFA 暂不在当前范围。</p></div>' +
    '<div class="page-actions"><button class="btn btn-primary" type="button" data-refresh-admins>' + icon('refresh', 16) + '刷新</button></div></div>' +
    '<div class="mini-stats">' +
      '<div class="card mini-stat"><div class="mini-label">管理员来源</div><div class="mini-value compact">白名单</div><div class="mini-hint">环境变量 ADMIN_EMAILS</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">认证方式</div><div class="mini-value green compact">Web 会话</div><div class="mini-hint">复用现有 Web 登录与刷新 Cookie</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">MFA</div><div class="mini-value gold">后续</div><div class="mini-hint">首版不启用</div></div>' +
    '</div>' +
    '<div class="two-col">' +
      '<section class="card"><div class="card-head"><div><h3 class="card-title">当前管理员</h3><p class="card-sub">当前登录管理员，来自环境变量白名单</p></div><span class="badge badge-green">启用中</span></div>' +
        '<div class="card-body"><div class="user-cell">' + avatar(name) + '<div><div class="user-name">' + escapeHtml(name) + ' <span class="badge badge-blue no-dot">当前管理员</span></div><div class="user-handle">@' + escapeHtml(me.username) + ' · ' + escapeHtml(me.emailMasked) + '</div></div></div>' +
        '<div class="detail-list spaced-top-sm">' +
          '<div class="detail-row"><span class="key">管理员 ID</span><span class="val mono">' + escapeHtml(me.id) + '</span></div>' +
          '<div class="detail-row"><span class="key">认证方式</span><span class="val">现有 Web Cookie + 管理员白名单</span></div>' +
          '<div class="detail-row"><span class="key">模式</span><span class="val">' + escapeHtml(me.mode === 'single_allowlist' ? '邮箱白名单' : me.mode) + '</span></div>' +
          '<div class="detail-row"><span class="key">邮箱</span><span class="val mono" title="邮箱已脱敏">' + escapeHtml(me.emailMasked) + '</span></div>' +
        '</div></div></section>' +
      '<section class="card"><div class="card-head"><div><h3 class="card-title">首版范围</h3><p class="card-sub">当前明确不做的管理员能力</p></div><span class="pill">邮箱白名单</span></div>' +
        '<div class="card-body"><div class="detail-list">' + scopeHtml + '</div></div></section>' +
    '</div>' +
    '<section class="card spaced-top"><div class="card-head"><div><h3 class="card-title">后续规划</h3><p class="card-sub">出现多个管理员或明确的安全需求后再引入</p></div><span class="pill">暂不实现</span></div>' +
      '<div class="card-body"><div class="timeline">' + futureHtml + '</div></div></section>';

  container.addEventListener('click', (event) => {
    if (event.target.closest('[data-refresh-admins]')) ctx.refresh();
  }, { signal: ctx.signal });
}

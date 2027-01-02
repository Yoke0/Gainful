import { apiGet, apiPost } from '../api.js';
import {
  avatar, badge, closeDrawer, drawerContent, emptyRow, errorBanner, escapeHtml, formatDate, formatDateTime,
  formatNumber, formatRelative, icon, openDrawer, renderAuditTimeline, renderPagination, selectHtml, showConfirm, toast,
} from '../ui.js';

export const title = '用户与账户';

const PAGE_SIZE = 20;
const state = { page: 1, q: '', verified: 'all', active: 'all' };
let drawerRequestSeq = 0;

export async function render(container, ctx) {
  const overview = await apiGet('/api/admin/overview', null, ctx.signal);
  const counts = overview.counts;
  const verifiedShare = counts.totalUsers > 0 ? ((counts.verifiedUsers / counts.totalUsers) * 100).toFixed(1) : '0.0';

  container.innerHTML =
    '<div class="page-head"><div><h1>用户与账户</h1><p>查看注册用户、验证状态与活跃情况；邮箱由服务端脱敏，进入详情可撤销会话。</p></div>' +
    '<div class="page-actions"><button class="btn btn-primary" type="button" data-refresh-users>' + icon('refresh', 16) + '刷新</button></div></div>' +
    '<div class="mini-stats">' +
      '<div class="card mini-stat"><div class="mini-label">注册用户</div><div class="mini-value">' + formatNumber(counts.totalUsers) + '</div><div class="mini-hint">今日新增 ' + formatNumber(counts.usersToday) + ' 位</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">邮箱已验证</div><div class="mini-value green">' + verifiedShare + '%</div><div class="mini-hint">' + formatNumber(counts.verifiedUsers) + ' 位已验证</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">待验证账户</div><div class="mini-value gold">' + formatNumber(counts.totalUsers - counts.verifiedUsers) + '</div><div class="mini-hint">可提醒用户完成邮箱验证</div></div>' +
    '</div>' +
    '<div class="filter-bar">' +
      '<div class="field">' + icon('search', 16) + '<input class="input" id="usersSearch" type="search" placeholder="搜索用户名、昵称、邮箱或用户 ID" aria-label="搜索用户" autocomplete="off" value="' + escapeHtml(state.q) + '"></div>' +
      selectHtml('usersVerified', '邮箱状态筛选', [['all', '全部邮箱状态'], ['verified', '已验证'], ['unverified', '待验证']], state.verified) +
      selectHtml('usersActive', '活跃时间筛选', [['all', '全部活跃时间'], ['24h', '24 小时内活跃'], ['7d', '7 天内活跃'], ['30d', '30 天内活跃']], state.active) +
      '<button class="btn btn-ghost btn-sm" type="button" data-reset-users>重置</button>' +
      '<div class="filter-meta" id="usersCount"></div>' +
    '</div>' +
    '<div id="usersError"></div>' +
    '<section class="card table-card">' +
      '<div class="table-hint">' + icon('arrowRight', 13) + '左右滑动查看完整字段</div>' +
      '<div class="table-scroll"><table class="data-table" aria-label="用户列表"><thead><tr><th>用户</th><th>邮箱</th><th>状态</th><th class="align-right">交易</th><th class="align-right">会话</th><th>最近活跃</th><th>注册时间</th><th></th></tr></thead><tbody id="usersTableBody"></tbody></table></div>' +
      '<div id="usersPagination"></div>' +
    '</section>';

  const tbody = container.querySelector('#usersTableBody');
  const paginationEl = container.querySelector('#usersPagination');
  const countEl = container.querySelector('#usersCount');
  const errorEl = container.querySelector('#usersError');
  let listController = null;
  let searchTimer = null;
  ctx.signal.addEventListener('abort', () => {
    if (listController) listController.abort();
    if (searchTimer) window.clearTimeout(searchTimer);
  }, { once: true });

  function showListError(message) {
    errorEl.innerHTML = errorBanner(message);
    const button = errorEl.querySelector('[data-users-retry]');
    if (!button) {
      const retry = errorEl.querySelector('[data-retry]');
      if (retry) retry.setAttribute('data-users-retry', '1');
    }
    tbody.innerHTML = emptyRow(8, '加载失败', '请检查网络后重试。');
    paginationEl.innerHTML = '';
    countEl.textContent = '';
  }

  async function loadList() {
    if (ctx.signal.aborted) return;
    if (listController) listController.abort();
    listController = new AbortController();
    errorEl.innerHTML = '';
    try {
      const data = await apiGet('/api/admin/users', {
        page: state.page, pageSize: PAGE_SIZE, q: state.q, verified: state.verified, active: state.active,
      }, listController.signal);
      state.page = data.page;
      renderRows(data);
    } catch (error) {
      if (error && error.name === 'AbortError') return;
      if (error && (error.status === 401 || error.status === 403)) return;
      showListError(error && error.message ? error.message : '加载用户失败');
    }
  }

  function renderRows(data) {
    countEl.textContent = '共 ' + formatNumber(data.total) + ' 位用户';
    if (!data.items || data.items.length === 0) {
      const filtered = state.q || state.verified !== 'all' || state.active !== 'all';
      tbody.innerHTML = filtered ? emptyRow(8, '没有找到匹配的用户', '试试调整搜索词或筛选条件。') : emptyRow(8, '暂无用户', '注册用户会显示在这里。');
    } else {
      tbody.innerHTML = data.items.map((user) => {
        const name = user.nickname || user.username;
        const lastActive = user.lastActiveAt
          ? '<div class="cell-main">' + escapeHtml(formatRelative(user.lastActiveAt)) + '</div><div class="cell-sub">' + escapeHtml(formatDate(user.lastActiveAt)) + '</div>'
          : '<span class="muted">—</span>';
        return '<tr>' +
          '<td><div class="user-cell">' + avatar(name) + '<div><div class="user-name">' + escapeHtml(name) + '</div><div class="user-handle">@' + escapeHtml(user.username) + '</div></div></div></td>' +
          '<td><div class="email-cell" title="邮箱已脱敏">' + escapeHtml(user.emailMasked) + '</div></td>' +
          '<td>' + (user.emailVerified ? badge('已验证', 'green') : badge('待验证', 'gold')) + '</td>' +
          '<td class="align-right mono">' + formatNumber(user.transactionCount) + '</td>' +
          '<td class="align-right mono">' + formatNumber(user.activeSessionCount) + '</td>' +
          '<td>' + lastActive + '</td>' +
          '<td>' + escapeHtml(formatDate(user.createdAt)) + '</td>' +
          '<td><div class="row-actions"><button class="btn btn-ghost btn-xs" type="button" data-view-user="' + escapeHtml(user.id) + '">查看 ' + icon('chevronRight', 13) + '</button></div></td>' +
          '</tr>';
      }).join('');
    }
    paginationEl.innerHTML = renderPagination({
      page: data.page, totalPages: data.totalPages, total: data.total, pageSize: data.pageSize, unit: '位用户',
    });
  }

  function drawerOpen() {
    const host = document.getElementById('drawerHost');
    return Boolean(host && host.firstElementChild);
  }

  async function openUser(userId) {
    const requestSeq = ++drawerRequestSeq;
    openDrawer(drawerContent('用户详情', '正在加载…', '<div class="loading-card"><div class="skeleton-line"></div><div class="skeleton-line short"></div></div>', ''));
    try {
      const detail = await apiGet('/api/admin/users/' + encodeURIComponent(userId), null, ctx.signal);
      if (requestSeq !== drawerRequestSeq || !drawerOpen()) return;
      renderUserDrawer(detail, userId);
    } catch (error) {
      if (error && error.name === 'AbortError') return;
      if (error && (error.status === 401 || error.status === 403)) return;
      if (requestSeq !== drawerRequestSeq || !drawerOpen()) return;
      openDrawer(drawerContent('用户详情', '加载失败', '<div class="error-banner"><span>' + escapeHtml(error && error.message ? error.message : '无法加载用户详情') + '</span></div>', ''));
    }
  }

  function renderUserDrawer(detail, userId) {
    const name = detail.nickname || detail.username;
    const sessions = detail.activeSessions || [];
    let sessionsHtml = '';
    if (sessions.length === 0) {
      sessionsHtml = '<div class="empty-cell"><strong>没有活跃会话</strong>该用户当前没有登录中的设备。</div>';
    } else {
      sessions.forEach((session) => {
        sessionsHtml += '<div class="device-item"><div class="device-item-icon">' + icon(platformIcon(session.platformGroup), 15) + '</div>' +
          '<div class="device-item-main"><div class="device-item-title">' + escapeHtml(session.deviceLabel) + (session.isCurrent ? ' · 当前管理台会话' : '') + '</div>' +
          '<div class="device-item-sub">' + escapeHtml(session.ipMasked || 'IP 未知') + ' · 最近活跃 ' + escapeHtml(formatRelative(session.lastActiveAt)) + ' · 到期 ' + escapeHtml(formatDateTime(session.expiresAt)) + '</div></div>' +
          '<span class="badge badge-green no-dot">活跃</span></div>';
      });
    }
    const body =
      '<div class="user-cell">' + avatar(name) + '<div><div class="user-name">' + escapeHtml(name) + '</div><div class="user-handle">@' + escapeHtml(detail.username) + '</div></div>' +
      (detail.emailVerified ? badge('已验证', 'green') : badge('待验证', 'gold')) + '</div>' +
      '<div class="detail-grid">' +
        '<div class="detail-box"><strong>' + formatNumber(detail.transactionCount) + '</strong><span>有效交易</span></div>' +
        '<div class="detail-box"><strong>' + formatNumber(detail.activeSessionCount) + '</strong><span>活跃会话</span></div>' +
        '<div class="detail-box"><strong>' + formatNumber(detail.activeSessions.length) + '</strong><span>设备列表</span></div>' +
      '</div>' +
      '<div class="drawer-section"><h3 class="drawer-section-title">账户信息</h3><div class="detail-list">' +
        '<div class="detail-row"><span class="key">用户 ID</span><span class="val mono">' + escapeHtml(detail.id) + '</span></div>' +
        '<div class="detail-row"><span class="key">邮箱</span><span class="val mono" title="邮箱已脱敏">' + escapeHtml(detail.emailMasked) + '</span></div>' +
        '<div class="detail-row"><span class="key">验证时间</span><span class="val">' + escapeHtml(detail.emailVerifiedAt ? formatDateTime(detail.emailVerifiedAt) : '未验证') + '</span></div>' +
        '<div class="detail-row"><span class="key">注册时间</span><span class="val">' + escapeHtml(formatDateTime(detail.createdAt)) + '</span></div>' +
        '<div class="detail-row"><span class="key">最近活跃</span><span class="val">' + escapeHtml(detail.lastActiveAt ? formatDateTime(detail.lastActiveAt) : '—') + '</span></div>' +
        '<div class="detail-row"><span class="key">密码强度</span><span class="val">' + escapeHtml(strengthLabel(detail.passwordStrength)) + '</span></div>' +
        '<div class="detail-row"><span class="key">邮箱状态</span><span class="val">' + (detail.emailVerified ? '已验证' : '待验证') + '</span></div>' +
      '</div></div>' +
      '<div class="drawer-section"><h3 class="drawer-section-title">活跃设备（' + sessions.length + '）</h3>' + sessionsHtml + '</div>' +
      '<div class="drawer-section"><h3 class="drawer-section-title">最近审计</h3>' + renderAuditTimeline(detail.recentAudit || []) + '</div>';
    const revocableCount = sessions.filter((session) => !session.isCurrent).length;
    const revokeButton = '<button class="btn btn-danger" type="button" data-revoke-all="' + escapeHtml(userId) + '" data-revoke-count="' + revocableCount + '" data-user-label="' + escapeHtml(name) + '"' + (revocableCount === 0 ? ' disabled' : '') + '>' +
      icon('monitor', 15) + '撤销活跃会话（' + formatNumber(revocableCount) + '）</button>';
    openDrawer(drawerContent('用户详情', '@' + detail.username + ' · 打开详情已写入审计', body, revokeButton));
    const drawerRevokeButton = document.querySelector('#drawerHost [data-revoke-all]');
    if (drawerRevokeButton) {
      drawerRevokeButton.addEventListener('click', () => confirmRevokeAll(userId, revocableCount, name));
    }
  }

  function confirmRevokeAll(userId, count, label) {
    showConfirm({
      title: '撤销全部活跃会话？',
      message: '将立即撤销 <strong>' + escapeHtml(label) + '</strong> 的 <strong>' + formatNumber(count) + '</strong> 个活跃会话。若目标是当前管理员，会保留当前管理台会话。',
      confirmLabel: '确认撤销',
      tone: 'danger',
      requireReason: true,
      reasonLabel: '撤销原因',
      reasonPlaceholder: '例如：账号疑似泄露 / 用户申诉 / 设备丢失',
      onConfirm: async (reason) => {
        const result = await apiPost('/api/admin/users/' + encodeURIComponent(userId) + '/sessions/revoke-all', { reason: reason });
        toast('已撤销 ' + result.revokedCount + ' 个会话');
        closeDrawer();
        window.dispatchEvent(new CustomEvent('admin:data-changed'));
        await loadList();
      },
    });
  }

  function platformIcon(group) {
    if (group === 'android' || group === 'ios') return 'monitor';
    if (group === 'desktop') return 'monitor';
    return 'monitor';
  }

  function strengthLabel(value) {
    if (!value) return '—';
    const map = { WEAK: '弱', FAIR: '一般', MEDIUM: '中', STRONG: '强' };
    return map[value] || value;
  }

  function resetFilters() {
    state.page = 1;
    state.q = '';
    state.verified = 'all';
    state.active = 'all';
    container.querySelector('#usersSearch').value = '';
    container.querySelector('#usersVerified').value = 'all';
    container.querySelector('#usersActive').value = 'all';
    loadList();
  }

  container.addEventListener('click', (event) => {
    const retry = event.target.closest('[data-users-retry]');
    if (retry) {
      loadList();
      return;
    }
    if (event.target.closest('[data-refresh-users]')) {
      loadList();
      return;
    }
    if (event.target.closest('[data-reset-users]')) {
      resetFilters();
      return;
    }
    const pageButton = event.target.closest('#usersPagination [data-page-nav]');
    if (pageButton) {
      if (pageButton.disabled) return;
      state.page += pageButton.getAttribute('data-page-nav') === 'next' ? 1 : -1;
      loadList();
      return;
    }
    const viewButton = event.target.closest('[data-view-user]');
    if (viewButton) {
      openUser(viewButton.getAttribute('data-view-user'));
    }
  }, { signal: ctx.signal });

  container.addEventListener('change', (event) => {
    if (event.target.id === 'usersVerified') {
      state.verified = event.target.value;
      state.page = 1;
      loadList();
    } else if (event.target.id === 'usersActive') {
      state.active = event.target.value;
      state.page = 1;
      loadList();
    }
  }, { signal: ctx.signal });

  const searchInput = container.querySelector('#usersSearch');
  searchInput.addEventListener('input', () => {
    window.clearTimeout(searchTimer);
    searchTimer = window.setTimeout(() => {
      if (ctx.signal.aborted) return;
      state.q = searchInput.value.trim();
      state.page = 1;
      loadList();
    }, 250);
  }, { signal: ctx.signal });

  await loadList();
}

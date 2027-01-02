import { apiGet, apiPost } from '../api.js';
import {
  badge, emptyRow, errorBanner, escapeHtml, formatDateTime, formatNumber, formatRelative, icon,
  renderPagination, selectHtml, showConfirm, toast,
} from '../ui.js';

export const title = '在线会话';

const PAGE_SIZE = 20;
const state = { page: 1, q: '', status: 'active', platform: 'all' };
const PLATFORM_LABELS = { android: 'Android', ios: 'iOS', desktop: '桌面端', web: 'Web', other: '其他' };

function platformLabel(group) {
  return PLATFORM_LABELS[group] || '其他';
}

function statusBadge(session) {
  if (session.status === 'revoked') return badge('已撤销', 'red');
  if (session.status === 'expired') return badge('已过期', 'muted');
  if (session.expiresAt && session.expiresAt - Date.now() < 24 * 60 * 60 * 1000) return badge('即将到期', 'gold');
  return badge('活跃', 'green');
}

export async function render(container, ctx) {
  const [overview, revoked] = await Promise.all([
    apiGet('/api/admin/overview', null, ctx.signal),
    apiGet('/api/admin/sessions', { status: 'revoked', page: 1, pageSize: 1 }, ctx.signal),
  ]);

  container.innerHTML =
    '<div class="page-head"><div><h1>在线会话</h1><p>查看用户登录设备与到期时间，必要时撤销单个会话；IP 由服务端脱敏，当前管理台会话不会被误撤销。</p></div>' +
    '<div class="page-actions"><button class="btn btn-primary" type="button" data-refresh-sessions>' + icon('refresh', 16) + '刷新</button></div></div>' +
    '<div class="mini-stats" id="sessionStats"></div>' +
    '<div class="filter-bar">' +
      '<div class="field">' + icon('search', 16) + '<input class="input" id="sessionsSearch" type="search" placeholder="搜索用户、设备或会话 ID" aria-label="搜索会话" autocomplete="off" value="' + escapeHtml(state.q) + '"></div>' +
      selectHtml('sessionsStatus', '会话状态筛选', [['active', '活跃'], ['all', '全部状态'], ['expired', '已过期'], ['revoked', '已撤销']], state.status) +
      selectHtml('sessionsPlatform', '平台筛选', [['all', '全部平台'], ['android', 'Android'], ['ios', 'iOS'], ['desktop', '桌面端'], ['web', 'Web'], ['other', '其他']], state.platform) +
      '<button class="btn btn-ghost btn-sm" type="button" data-reset-sessions>重置</button>' +
      '<div class="filter-meta" id="sessionsCount"></div>' +
    '</div>' +
    '<div id="sessionsError"></div>' +
    '<section class="card table-card">' +
      '<div class="table-hint">' + icon('arrowRight', 13) + '左右滑动查看完整字段</div>' +
      '<div class="table-scroll"><table class="data-table" aria-label="在线会话列表"><thead><tr><th>用户</th><th>设备</th><th>平台</th><th>IP 地址</th><th>最近活跃</th><th>到期时间</th><th>状态</th><th></th></tr></thead><tbody id="sessionsTableBody"></tbody></table></div>' +
      '<div id="sessionsPagination"></div>' +
    '</section>';

  const tbody = container.querySelector('#sessionsTableBody');
  const paginationEl = container.querySelector('#sessionsPagination');
  const countEl = container.querySelector('#sessionsCount');
  const errorEl = container.querySelector('#sessionsError');
  const statsEl = container.querySelector('#sessionStats');
  let listController = null;
  let searchTimer = null;
  ctx.signal.addEventListener('abort', () => {
    if (listController) listController.abort();
    if (searchTimer) window.clearTimeout(searchTimer);
  }, { once: true });

  function renderStats(counts) {
    statsEl.innerHTML =
      '<div class="card mini-stat"><div class="mini-label">活跃会话</div><div class="mini-value green">' + formatNumber(counts.activeSessions) + '</div><div class="mini-hint">当前未撤销且未过期</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">即将到期</div><div class="mini-value gold">' + formatNumber(counts.expiringSessions) + '</div><div class="mini-hint">24 小时内到期</div></div>' +
      '<div class="card mini-stat"><div class="mini-label">已撤销会话</div><div class="mini-value red" id="revokedSessionCount">—</div><div class="mini-hint">保留用于安全追踪</div></div>';
  }

  async function refreshStats() {
    try {
      const [latestOverview, revoked] = await Promise.all([
        apiGet('/api/admin/overview', null, ctx.signal),
        apiGet('/api/admin/sessions', { status: 'revoked', page: 1, pageSize: 1 }, ctx.signal),
      ]);
      renderStats(latestOverview.counts);
      const revokedEl = container.querySelector('#revokedSessionCount');
      if (revokedEl) revokedEl.textContent = formatNumber(revoked.total);
    } catch (error) {
      if (error && (error.name === 'AbortError' || error.status === 401 || error.status === 403)) return;
    }
  }

  renderStats(overview.counts);
  const initialRevokedEl = container.querySelector('#revokedSessionCount');
  if (initialRevokedEl) initialRevokedEl.textContent = formatNumber(revoked.total);

  function showListError(message) {
    errorEl.innerHTML = errorBanner(message);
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
      const data = await apiGet('/api/admin/sessions', {
        page: state.page, pageSize: PAGE_SIZE, q: state.q, status: state.status, platform: state.platform,
      }, listController.signal);
      state.page = data.page;
      renderRows(data);
    } catch (error) {
      if (error && error.name === 'AbortError') return;
      if (error && (error.status === 401 || error.status === 403)) return;
      showListError(error && error.message ? error.message : '加载会话失败');
    }
  }

  function renderRows(data) {
    countEl.textContent = '共 ' + formatNumber(data.total) + ' 个会话';
    if (!data.items || data.items.length === 0) {
      tbody.innerHTML = emptyRow(8, '没有找到匹配的会话', '试试调整搜索词或筛选条件。');
    } else {
      tbody.innerHTML = data.items.map((session) => {
        const name = session.nickname || session.username;
        const actions = session.isCurrent
          ? '<button class="btn btn-ghost btn-xs" type="button" disabled>当前会话</button>'
          : (session.status === 'active'
            ? '<button class="btn btn-danger btn-xs" type="button" data-revoke-session="' + escapeHtml(session.id) + '" data-session-user="' + escapeHtml(name) + '">撤销</button>'
            : '<button class="btn btn-ghost btn-xs" type="button" disabled>—</button>');
        return '<tr>' +
          '<td><div class="user-cell"><div><div class="user-name">' + escapeHtml(name) + '</div><div class="user-handle">@' + escapeHtml(session.username) + '</div></div></div></td>' +
          '<td><div class="cell-main">' + escapeHtml(session.deviceLabel) + '</div><div class="cell-sub mono">' + escapeHtml(session.id) + '</div></td>' +
          '<td>' + badge(platformLabel(session.platformGroup), session.platformGroup === 'web' ? 'purple' : 'muted', false) + '</td>' +
          '<td class="mono">' + escapeHtml(session.ipMasked || '—') + '</td>' +
          '<td><div class="cell-main">' + escapeHtml(formatRelative(session.lastActiveAt)) + '</div><div class="cell-sub">' + escapeHtml(formatDateTime(session.lastActiveAt)) + '</div></td>' +
          '<td>' + escapeHtml(formatDateTime(session.expiresAt)) + '</td>' +
          '<td>' + statusBadge(session) + (session.isCurrent ? ' ' + badge('当前', 'blue', false) : '') + '</td>' +
          '<td><div class="row-actions">' + actions + '</div></td>' +
          '</tr>';
      }).join('');
    }
    paginationEl.innerHTML = renderPagination({
      page: data.page, totalPages: data.totalPages, total: data.total, pageSize: data.pageSize, unit: '个会话',
    });
  }

  function resetFilters() {
    state.page = 1;
    state.q = '';
    state.status = 'active';
    state.platform = 'all';
    container.querySelector('#sessionsSearch').value = '';
    container.querySelector('#sessionsStatus').value = 'active';
    container.querySelector('#sessionsPlatform').value = 'all';
    loadList();
  }

  container.addEventListener('click', (event) => {
    const retry = event.target.closest('[data-retry]');
    if (retry) {
      loadList();
      return;
    }
    if (event.target.closest('[data-refresh-sessions]')) {
      refreshStats();
      loadList();
      return;
    }
    if (event.target.closest('[data-reset-sessions]')) {
      resetFilters();
      return;
    }
    const pageButton = event.target.closest('#sessionsPagination [data-page-nav]');
    if (pageButton) {
      if (pageButton.disabled) return;
      state.page += pageButton.getAttribute('data-page-nav') === 'next' ? 1 : -1;
      loadList();
      return;
    }
    const revokeButton = event.target.closest('[data-revoke-session]');
    if (revokeButton) {
      const sessionId = revokeButton.getAttribute('data-revoke-session');
      const userName = revokeButton.getAttribute('data-session-user');
      showConfirm({
        title: '撤销这个会话？',
        message: '将立即撤销 <strong>' + escapeHtml(userName) + '</strong> 的一个设备会话。该设备会被要求重新登录。',
        confirmLabel: '确认撤销',
        tone: 'danger',
        requireReason: true,
        reasonLabel: '撤销原因',
        reasonPlaceholder: '例如：设备丢失 / 用户申诉 / 异常登录',
        onConfirm: async (reason) => {
          await apiPost('/api/admin/sessions/' + encodeURIComponent(sessionId) + '/revoke', { reason: reason });
          toast('会话已撤销');
          window.dispatchEvent(new CustomEvent('admin:data-changed'));
          refreshStats();
          await loadList();
        },
      });
    }
  }, { signal: ctx.signal });

  container.addEventListener('change', (event) => {
    if (event.target.id === 'sessionsStatus') {
      state.status = event.target.value;
      state.page = 1;
      loadList();
    } else if (event.target.id === 'sessionsPlatform') {
      state.platform = event.target.value;
      state.page = 1;
      loadList();
    }
  }, { signal: ctx.signal });

  const searchInput = container.querySelector('#sessionsSearch');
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

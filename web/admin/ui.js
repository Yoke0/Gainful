const ICONS = {
  grid: '<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
  users: '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
  monitor: '<rect x="2" y="3" width="20" height="14" rx="2"/><path d="M8 21h8M12 17v4"/>',
  receipt: '<path d="M4 2v20l2-1 2 1 2-1 2 1 2-1 2 1 2-1 2 1V2l-2 1-2-1-2 1-2-1-2 1-2-1-2 1Z"/><path d="M8 7h8M8 11h8M8 15h5"/>',
  mail: '<rect x="2" y="4" width="20" height="16" rx="2"/><path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7"/>',
  refresh: '<path d="M21 12a9 9 0 0 1-15.5 6.3L3 16"/><path d="M3 21v-5h5"/><path d="M3 12a9 9 0 0 1 15.5-6.3L21 8"/><path d="M21 3v5h-5"/>',
  shield: '<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z"/><path d="m9 12 2 2 4-4"/>',
  server: '<rect x="2" y="3" width="20" height="8" rx="2"/><rect x="2" y="13" width="20" height="8" rx="2"/><path d="M6 7h.01M6 17h.01"/>',
  menu: '<path d="M4 6h16M4 12h16M4 18h16"/>',
  collapse: '<path d="m15 18-6-6 6-6"/>',
  chevronRight: '<path d="m9 18 6-6-6-6"/>',
  chevronLeft: '<path d="m15 18-6-6 6-6"/>',
  chevronDown: '<path d="m6 9 6 6 6-6"/>',
  search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/>',
  close: '<path d="M18 6 6 18M6 6l12 12"/>',
  logout: '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><path d="m16 17 5-5-5-5"/><path d="M21 12H9"/>',
  check: '<path d="M20 6 9 17l-5-5"/>',
  alert: '<path d="M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0Z"/><path d="M12 9v4M12 17h.01"/>',
  clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
  user: '<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16-3"/>',
  lock: '<rect x="4" y="11" width="16" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>',
  key: '<circle cx="7.5" cy="15.5" r="4.5"/><path d="m10.7 12.3 8.3-8.3M15 8l2 2M18 5l2 2"/>',
  activity: '<path d="M22 12h-4l-3 8L9 4l-3 8H2"/>',
  database: '<ellipse cx="12" cy="5" rx="8" ry="3"/><path d="M4 5v6c0 1.7 3.6 3 8 3s8-1.3 8-3V5"/><path d="M4 11v6c0 1.7 3.6 3 8 3s8-1.3 8-3v-6"/>',
  arrowRight: '<path d="M5 12h14M13 6l6 6-6 6"/>',
  rotate: '<path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/>',
};

export function icon(name, size) {
  const px = size || 18;
  return '<svg class="icon" width="' + px + '" height="' + px + '" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">' + (ICONS[name] || '') + '</svg>';
}

export function hydrateIcons(root) {
  const scope = root || document;
  scope.querySelectorAll('[data-icon]').forEach((el) => {
    const size = Number(el.getAttribute('data-size')) || 15;
    el.innerHTML = icon(el.getAttribute('data-icon'), size);
  });
}

export function escapeHtml(value) {
  return String(value === null || value === undefined ? '' : value)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#039;');
}

const numberFormatter = new Intl.NumberFormat('zh-CN');
export function formatNumber(value) {
  return numberFormatter.format(Number(value) || 0);
}

function pad(value) {
  return String(value).padStart(2, '0');
}

export function formatDate(epoch) {
  if (!epoch) return '—';
  const date = new Date(epoch);
  if (Number.isNaN(date.getTime())) return '—';
  return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate());
}

export function formatTime(epoch) {
  if (!epoch) return '—';
  const date = new Date(epoch);
  if (Number.isNaN(date.getTime())) return '—';
  return pad(date.getHours()) + ':' + pad(date.getMinutes());
}

export function formatDateTime(epoch) {
  if (!epoch) return '—';
  return formatDate(epoch) + ' ' + formatTime(epoch);
}

export function formatRelative(epoch) {
  if (!epoch) return '未知';
  const now = Date.now();
  const diff = now - Number(epoch);
  if (diff < 0) return formatDateTime(epoch);
  if (diff < 60 * 1000) return '刚刚';
  if (diff < 60 * 60 * 1000) return Math.floor(diff / 60000) + ' 分钟前';
  if (diff < 24 * 60 * 60 * 1000) return Math.floor(diff / 3600000) + ' 小时前';
  if (diff < 7 * 24 * 60 * 60 * 1000) return Math.floor(diff / 86400000) + ' 天前';
  return formatDate(epoch);
}

export function formatBytes(bytes) {
  const value = Number(bytes) || 0;
  if (value >= 1024 * 1024) return (value / (1024 * 1024)).toFixed(value % (1024 * 1024) === 0 ? 0 : 1) + ' MB';
  if (value >= 1024) return Math.round(value / 1024) + ' KB';
  return value + ' B';
}

export function formatDuration(seconds) {
  const value = Number(seconds) || 0;
  if (value >= 86400) return Math.round(value / 86400) + ' 天';
  if (value >= 3600) return (value / 3600).toFixed(value % 3600 === 0 ? 0 : 1) + ' 小时';
  if (value >= 60) return Math.round(value / 60) + ' 分钟';
  return value + ' 秒';
}

export function shortId(value) {
  const text = String(value || '');
  if (text.length <= 12) return text;
  return text.slice(0, 8) + '…';
}

export function badge(label, tone, dot) {
  const cls = 'badge badge-' + (tone || 'muted') + (dot === false ? ' no-dot' : '');
  return '<span class="' + cls + '">' + escapeHtml(label) + '</span>';
}

export function initials(name) {
  const text = String(name || '?').trim();
  if (!text) return '?';
  return Array.from(text)[0].toUpperCase();
}

export function avatar(name) {
  return '<span class="avatar" aria-hidden="true">' + escapeHtml(initials(name)) + '</span>';
}

export function loadingCard(lines) {
  const count = lines || 5;
  let html = '<div class="card loading-card" role="status" aria-label="加载中">';
  for (let i = 0; i < count; i += 1) {
    html += '<div class="skeleton-line' + (i === count - 1 ? ' short' : '') + '"></div>';
  }
  html += '</div>';
  return html;
}

export function errorBanner(message) {
  return '<div class="error-banner" role="alert"><span>' + escapeHtml(message || '加载失败') + '</span><button class="btn btn-secondary btn-sm" type="button" data-retry>重试</button></div>';
}

export function emptyRow(colspan, title, text) {
  return '<tr><td colspan="' + colspan + '"><div class="empty-cell"><strong>' + escapeHtml(title || '没有找到匹配的记录') + '</strong>' + escapeHtml(text || '试试调整搜索词或筛选条件。') + '</div></td></tr>';
}

export function selectHtml(id, label, options, current) {
  let html = '<div class="select-wrap"><select class="select" id="' + id + '" aria-label="' + escapeHtml(label) + '">';
  options.forEach((option) => {
    const selected = option[0] === current ? ' selected' : '';
    html += '<option value="' + escapeHtml(option[0]) + '"' + selected + '>' + escapeHtml(option[1]) + '</option>';
  });
  html += '</select><span class="select-caret">' + icon('chevronDown', 14) + '</span></div>';
  return html;
}

export function renderPagination(options) {
  const total = Number(options.total) || 0;
  const pages = Math.max(1, Number(options.totalPages) || 1);
  const page = Math.min(Math.max(1, Number(options.page) || 1), pages);
  const size = Number(options.pageSize) || 20;
  const start = total === 0 ? 0 : (page - 1) * size + 1;
  const end = Math.min(total, page * size);
  const unit = options.unit || '条';
  return '<div class="pagination"><div>显示 ' + formatNumber(start) + '–' + formatNumber(end) + '，共 ' + formatNumber(total) + ' ' + escapeHtml(unit) + '</div>' +
    '<div class="pagination-right">' +
    '<button class="btn btn-ghost btn-xs" type="button" data-page-nav="prev" aria-label="上一页"' + (page <= 1 ? ' disabled' : '') + '>' + icon('chevronLeft', 14) + '</button>' +
    '<span class="page-num">' + page + ' / ' + pages + '</span>' +
    '<button class="btn btn-ghost btn-xs" type="button" data-page-nav="next" aria-label="下一页"' + (page >= pages ? ' disabled' : '') + '>' + icon('chevronRight', 14) + '</button>' +
    '</div></div>';
}

export const AUDIT_ACTIONS = {
  'admin.login': { label: '登录管理台', tone: 'blue', icon: 'user', category: 'system' },
  'admin.logout': { label: '退出管理台', tone: 'muted', icon: 'logout', category: 'system' },
  'user.viewed': { label: '查看用户详情', tone: 'blue', icon: 'user', category: 'account' },
  'session.revoked': { label: '撤销单个会话', tone: 'gold', icon: 'monitor', category: 'account' },
  'user.sessions_revoked': { label: '撤销用户会话', tone: 'gold', icon: 'monitor', category: 'account' },
};

export function auditMeta(action) {
  return AUDIT_ACTIONS[action] || { label: action || '未知操作', tone: 'muted', icon: 'shield', category: 'other' };
}

export function auditDescription(entry) {
  const meta = auditMeta(entry.action);
  let text = meta.label;
  if (entry.targetId) text += ' · 对象 ' + shortId(entry.targetId);
  if (entry.reason) text += ' · 原因：' + entry.reason;
  return text;
}

export function renderAuditTimeline(entries) {
  if (!entries || entries.length === 0) {
    return '<div class="empty-cell"><strong>暂无审计记录</strong>管理操作会记录在这里。</div>';
  }
  let html = '<div class="timeline">';
  entries.forEach((entry) => {
    const meta = auditMeta(entry.action);
    html += '<div class="timeline-item">' +
      '<div class="timeline-icon ' + escapeHtml(meta.tone === 'muted' ? '' : meta.tone) + '">' + icon(meta.icon, 14) + '</div>' +
      '<div class="timeline-main"><div class="timeline-title">' + escapeHtml(entry.actorUsername || '管理员') + ' · ' + escapeHtml(meta.label) + '</div>' +
      '<div class="timeline-desc">' + escapeHtml(auditDescription(entry)) + '</div></div>' +
      '<div class="timeline-time">' + escapeHtml(formatRelative(entry.createdAt)) + '</div>' +
      '</div>';
  });
  html += '</div>';
  return html;
}

export function drawerContent(title, subtitle, body, footer) {
  return '<div class="drawer-head"><div><h2 class="drawer-title">' + escapeHtml(title) + '</h2><div class="drawer-sub">' + escapeHtml(subtitle || '') + '</div></div>' +
    '<button class="icon-btn" type="button" data-close-drawer aria-label="关闭详情" title="关闭">' + icon('close', 18) + '</button></div>' +
    '<div class="drawer-body">' + body + '</div>' +
    (footer ? '<div class="drawer-foot">' + footer + '</div>' : '');
}

let lastFocusBeforeDrawer = null;
let lastFocusBeforeModal = null;

function focusableWithin(container) {
  return Array.from(container.querySelectorAll('button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])'))
    .filter((element) => element.offsetParent !== null);
}

function trapFocus(container, event) {
  const focusable = focusableWithin(container);
  if (focusable.length === 0) return;
  const first = focusable[0];
  const last = focusable[focusable.length - 1];
  if (!container.contains(document.activeElement)) {
    event.preventDefault();
    first.focus();
    return;
  }
  if (event.shiftKey && document.activeElement === first) {
    event.preventDefault();
    last.focus();
  } else if (!event.shiftKey && document.activeElement === last) {
    event.preventDefault();
    first.focus();
  }
}

export function closeDrawer() {
  const host = document.getElementById('drawerHost');
  if (host) host.innerHTML = '';
  if (lastFocusBeforeDrawer && document.contains(lastFocusBeforeDrawer)) lastFocusBeforeDrawer.focus();
  lastFocusBeforeDrawer = null;
}

export function openDrawer(html) {
  const host = document.getElementById('drawerHost');
  if (!host) return;
  if (!lastFocusBeforeDrawer) lastFocusBeforeDrawer = document.activeElement instanceof HTMLElement ? document.activeElement : null;
  host.innerHTML = '<div class="drawer-overlay" id="drawerOverlay"><aside class="drawer" role="dialog" aria-modal="true" aria-label="详情">' + html + '</aside></div>';
  const overlay = document.getElementById('drawerOverlay');
  if (overlay) {
    overlay.addEventListener('click', (event) => {
      if (event.target === overlay || event.target.closest('[data-close-drawer]')) closeDrawer();
    });
  }
  hydrateIcons(host);
  const first = focusableWithin(host)[0];
  if (first) first.focus();
}

export function closeModal() {
  const host = document.getElementById('modalHost');
  if (host) host.innerHTML = '';
  if (lastFocusBeforeModal && document.contains(lastFocusBeforeModal)) lastFocusBeforeModal.focus();
  lastFocusBeforeModal = null;
}

export function showConfirm(options) {
  const host = document.getElementById('modalHost');
  if (!host) return;
  lastFocusBeforeModal = document.activeElement instanceof HTMLElement ? document.activeElement : null;
  const requireReason = Boolean(options.requireReason);
  const danger = options.tone === 'danger';
  let html = '<div class="modal-backdrop" id="modalBackdrop"><div class="modal" role="' + (requireReason ? 'dialog' : 'alertdialog') + '" aria-modal="true" aria-labelledby="modalTitle">' +
    '<div class="modal-icon' + (danger ? ' danger' : '') + '">' + icon(danger ? 'alert' : 'shield', 20) + '</div>' +
    '<h3 id="modalTitle">' + escapeHtml(options.title || '确认操作') + '</h3>' +
    '<p class="modal-message">' + (options.message || '') + '</p>';
  if (requireReason) {
    html += '<div class="reason-field"><label for="confirmReason">' + escapeHtml(options.reasonLabel || '操作原因') + '</label>' +
      '<textarea class="input" id="confirmReason" maxlength="500" placeholder="' + escapeHtml(options.reasonPlaceholder || '请填写本次操作的原因') + '"></textarea></div>';
  }
  html += '<div class="reason-error hidden" id="modalError" role="alert"></div>' +
    '<div class="modal-actions"><button class="btn btn-secondary" type="button" data-modal-cancel>取消</button>' +
    '<button class="btn ' + (danger ? 'btn-danger' : 'btn-primary') + '" type="button" data-modal-confirm>' + escapeHtml(options.confirmLabel || '确认') + '</button></div>' +
    '</div></div>';
  host.innerHTML = html;
  const backdrop = document.getElementById('modalBackdrop');
  if (backdrop) {
    backdrop.addEventListener('click', (event) => {
      if (event.target.id === 'modalBackdrop') closeModal();
    });
  }
  const cancelButton = host.querySelector('[data-modal-cancel]');
  const confirmButton = host.querySelector('[data-modal-confirm]');
  const reasonInput = host.querySelector('#confirmReason');
  const errorEl = host.querySelector('#modalError');
  if (cancelButton) cancelButton.addEventListener('click', closeModal);
  if (confirmButton) {
    confirmButton.addEventListener('click', () => {
      const reason = reasonInput ? reasonInput.value.trim() : null;
      if (requireReason && !reason) {
        if (errorEl) {
          errorEl.textContent = '请填写原因后再继续';
          errorEl.classList.remove('hidden');
        }
        if (reasonInput) reasonInput.focus();
        return;
      }
      confirmButton.disabled = true;
      if (cancelButton) cancelButton.disabled = true;
      Promise.resolve(options.onConfirm ? options.onConfirm(reason) : undefined)
        .then(() => closeModal())
        .catch((error) => {
          if (errorEl) {
            errorEl.textContent = error && error.message ? error.message : '操作失败，请稍后重试';
            errorEl.classList.remove('hidden');
          }
          confirmButton.disabled = false;
          if (cancelButton) cancelButton.disabled = false;
        });
    });
  }
  if (reasonInput) reasonInput.focus();
  else if (cancelButton) cancelButton.focus();
}

export function toast(message, type) {
  const host = document.getElementById('toastHost');
  if (!host) return;
  const element = document.createElement('div');
  element.className = 'toast' + (type === 'error' ? ' error' : '');
  element.innerHTML = icon(type === 'error' ? 'alert' : 'check', 16) + '<span>' + escapeHtml(message) + '</span>';
  host.appendChild(element);
  window.setTimeout(() => {
    element.classList.add('leaving');
    window.setTimeout(() => element.remove(), 200);
  }, 3200);
}

if (typeof document !== 'undefined') {
  document.addEventListener('keydown', (event) => {
    const modalHost = document.getElementById('modalHost');
    const drawerHost = document.getElementById('drawerHost');
    if (event.key === 'Escape') {
      if (modalHost && modalHost.firstElementChild) {
        closeModal();
        return;
      }
      if (drawerHost && drawerHost.firstElementChild) {
        closeDrawer();
        return;
      }
    }
    if (event.key === 'Tab') {
      if (modalHost && modalHost.firstElementChild) trapFocus(modalHost.firstElementChild, event);
      else if (drawerHost && drawerHost.firstElementChild) trapFocus(drawerHost.firstElementChild, event);
    }
  });
}

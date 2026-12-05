import {
  escapeHtml,
  formatDateRange,
  formatShortDateTime,
  imageMarkup,
  isInPersonType,
  pointsLabel,
  truncate,
  typeLabel,
} from './helpers.js';

const ICONS = {
  arrow: '<path d="M5 12h14M13 6l6 6-6 6" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>',
  calendar: '<rect x="3" y="5" width="18" height="16" rx="3" stroke="currentColor" stroke-width="2"/><path d="M8 3v4M16 3v4M3 10h18" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>',
  clock: '<circle cx="12" cy="12" r="9" stroke="currentColor" stroke-width="2"/><path d="M12 7v5l3 2" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>',
  star: '<path d="m12 3 2.7 5.5 6 .9-4.35 4.25 1.03 6L12 16.8l-5.38 2.85 1.03-6L3.3 9.4l6-.9L12 3Z" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/>',
  gift: '<rect x="4" y="9" width="16" height="12" rx="2" stroke="currentColor" stroke-width="2"/><path d="M3 9h18M12 9v12M12 9c-2.5 0-4-1.5-4-3.5S9.5 3 12 9Zm0 0c2.5 0 4-1.5 4-3.5S14.5 3 12 9Z" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/>',
  coins: '<ellipse cx="12" cy="6" rx="8" ry="3" stroke="currentColor" stroke-width="2"/><path d="M4 6v6c0 1.7 3.6 3 8 3s8-1.3 8-3V6M4 12v6c0 1.7 3.6 3 8 3s8-1.3 8-3v-6" stroke="currentColor" stroke-width="2"/>',
  users: '<circle cx="9" cy="8" r="3.5" stroke="currentColor" stroke-width="2"/><path d="M2.5 20c.5-3.5 3-6 6.5-6s6 2.5 6.5 6M16 5.2a3.5 3.5 0 0 1 0 6.6M20.5 20c-.2-2.2-1.3-4.1-3-5.2" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>',
  shield: '<path d="M12 3 4.5 6v6c0 4.3 3.2 7.4 7.5 9 4.3-1.6 7.5-4.7 7.5-9V6L12 3Z" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/><path d="m9 12 2 2 4-4" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>',
  check: '<path d="m5 12 4.5 4.5L19 7" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>',
  alert: '<path d="M12 3 2.8 20h18.4L12 3Z" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/><path d="M12 9v4M12 17h.01" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>',
  edit: '<path d="M4 20h4l10-10-4-4L4 16v4ZM13.5 6.5l4 4M15 4l5 5" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>',
  plus: '<path d="M12 5v14M5 12h14" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>',
  search: '<circle cx="10.5" cy="10.5" r="6.5" stroke="currentColor" stroke-width="2"/><path d="m16 16 5 5" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>',
  qr: '<rect x="3" y="3" width="7" height="7" rx="1" stroke="currentColor" stroke-width="2"/><rect x="14" y="3" width="7" height="7" rx="1" stroke="currentColor" stroke-width="2"/><rect x="3" y="14" width="7" height="7" rx="1" stroke="currentColor" stroke-width="2"/><path d="M14 14h3v3h-3zM19 14h2v2M14 19h3M19 18v3" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>',
  clipboard: '<rect x="5" y="4" width="14" height="17" rx="2" stroke="currentColor" stroke-width="2"/><path d="M9 4.5V3h6v1.5M9 10h6M9 14h6M9 18h4" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>',
  home: '<path d="m3 11 9-8 9 8v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1v-9Z" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/>',
  refresh: '<path d="M20 7v5h-5M4 17v-5h5M6.1 9a7 7 0 0 1 11-2.3L20 9M4 15l2.9 2.3A7 7 0 0 0 17.9 15" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>',
  spark: '<path d="m12 2 1.9 6.1L20 10l-6.1 1.9L12 18l-1.9-6.1L4 10l6.1-1.9L12 2Z" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/><path d="m19 16 .8 2.2L22 19l-2.2.8L19 22l-.8-2.2L16 19l2.2-.8L19 16Z" fill="currentColor"/>',
  copy: '<rect x="8" y="8" width="12" height="12" rx="2" stroke="currentColor" stroke-width="2"/><path d="M16 8V5a1 1 0 0 0-1-1H5a1 1 0 0 0-1 1v10a1 1 0 0 0 1 1h3" stroke="currentColor" stroke-width="2"/>',
  external: '<path d="M14 4h6v6M20 4l-9 9M19 13v5a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h5" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>',
  filter: '<path d="M4 5h16l-6 7v6l-4 2v-8L4 5Z" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/>',
};

export function icon(name, size = 20) {
  const path = ICONS[name] ?? ICONS.spark;
  return `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" aria-hidden="true">${path}</svg>`;
}

export function toast(message, type = 'info', timeout = 4200) {
  const stack = document.querySelector('[data-toast-stack]');
  if (!stack) {
    return;
  }
  const item = document.createElement('div');
  item.className = `toast toast--${type}`;
  item.innerHTML = '<span class="toast__dot"></span><span></span>';
  item.lastElementChild.textContent = message;
  stack.append(item);
  window.setTimeout(() => {
    item.style.opacity = '0';
    item.style.transform = 'translateY(8px)';
    window.setTimeout(() => item.remove(), 220);
  }, timeout);
}

export function loadingBlock(text = 'Загружаем данные…') {
  return `<div class="loading-block">${escapeHtml(text)}</div>`;
}

export function emptyState(title, text = '', actionHtml = '') {
  return `
    <div class="empty-state">
      <div class="empty-state__icon">${icon('spark', 28)}</div>
      <div>
        <div class="semibold">${escapeHtml(title)}</div>
        ${text ? `<p class="muted small" style="margin-top:4px">${escapeHtml(text)}</p>` : ''}
      </div>
      ${actionHtml}
    </div>
  `;
}

export function typePill(type) {
  return `<span class="pill pill--accent">${escapeHtml(typeLabel(type))}</span>`;
}

export function catalogCard(event) {
  const badgeText = event.badge === 'ACTIVE' ? 'Идёт сейчас' : 'Скоро';
  const badgeClass = event.badge === 'ACTIVE' ? 'pill pill--success' : 'pill';
  const slots = isInPersonType(event.verificationType) && event.slotsTotal != null
    ? `<span class="muted tiny">${event.slotsAvailable} из ${event.slotsTotal} мест</span>`
    : '';
  const participated = event.myParticipationStatus
    ? `<span class="pill pill--success">${icon('check', 14)} Участие подтверждено</span>`
    : '';
  const registered = event.myRegistrationStatus === 'REGISTERED'
    ? '<span class="pill pill--accent">Вы записаны</span>'
    : '';

  return `
    <a class="catalog-card" href="#/catalog/${encodeURIComponent(event.id)}">
      <div class="catalog-card__media">
        ${imageMarkup(event.imageUrl, event.verificationType, event.title, 'catalog-card__img')}
        <span class="catalog-card__badge ${badgeClass}">${badgeText}</span>
        <span class="catalog-card__points">+${escapeHtml(pointsLabel(event.points))}</span>
      </div>
      <div class="catalog-card__body">
        <div class="row" style="gap:8px">
          ${typePill(event.verificationType)}
          ${participated}
          ${registered}
        </div>
        <h3 class="catalog-card__title">${escapeHtml(event.title)}</h3>
        <p class="catalog-card__text">${escapeHtml(truncate(event.description, 130))}</p>
        <div class="catalog-card__meta">
          <span>${icon('calendar', 16)} ${escapeHtml(formatDateRange(event.startsAt, event.endsAt))}</span>
          ${slots}
        </div>
      </div>
    </a>
  `;
}

export function statCard(label, value, iconName, tone = '') {
  return `
    <div class="stat-card ${tone ? `stat-card--${tone}` : ''}">
      <span class="stat-card__icon">${icon(iconName, 22)}</span>
      <span>
        <span class="stat-card__value">${escapeHtml(String(value))}</span>
        <span class="stat-card__label">${escapeHtml(label)}</span>
      </span>
    </div>
  `;
}

export function openModal({ title, subtitle = '', body = '', footer = '', wide = false }) {
  const root = document.querySelector('[data-modal-root]');
  if (!root) {
    return null;
  }
  root.innerHTML = `
    <div class="modal-backdrop" data-modal-backdrop>
      <div class="modal ${wide ? 'modal--wide' : ''}" role="dialog" aria-modal="true" aria-label="${escapeHtml(title)}">
        <div class="modal__head">
          <div>
            <h2>${escapeHtml(title)}</h2>
            ${subtitle ? `<p class="muted small" style="margin-top:4px">${escapeHtml(subtitle)}</p>` : ''}
          </div>
          <button class="modal__close" type="button" aria-label="Закрыть" data-modal-close>×</button>
        </div>
        <div class="modal__body">${body}</div>
        ${footer ? `<div class="modal__footer">${footer}</div>` : ''}
      </div>
    </div>
  `;
  const backdrop = root.querySelector('[data-modal-backdrop]');
  const close = () => closeModal();
  root.querySelector('[data-modal-close]')?.addEventListener('click', close);
  backdrop?.addEventListener('click', (event) => {
    if (event.target === backdrop) {
      close();
    }
  });
  document.addEventListener('keydown', onModalKeydown);
  return root.querySelector('.modal');
}

function onModalKeydown(event) {
  if (event.key === 'Escape') {
    closeModal();
  }
}

export function closeModal() {
  const root = document.querySelector('[data-modal-root]');
  if (root) {
    root.innerHTML = '';
  }
  document.removeEventListener('keydown', onModalKeydown);
}

export function confirmDialog({
  title = 'Подтвердите действие',
  message,
  confirmLabel = 'Подтвердить',
  cancelLabel = 'Отмена',
  danger = false,
}) {
  return new Promise((resolve) => {
    const modal = openModal({
      title,
      body: `<p class="muted">${escapeHtml(message)}</p>`,
      footer: `
        <div class="row" style="justify-content:flex-end">
          <button class="btn btn--secondary" type="button" data-confirm-cancel>${escapeHtml(cancelLabel)}</button>
          <button class="btn ${danger ? 'btn--danger' : 'btn--accent'}" type="button" data-confirm-ok>${escapeHtml(confirmLabel)}</button>
        </div>
      `,
    });
    if (!modal) {
      resolve(false);
      return;
    }
    modal.querySelector('[data-confirm-cancel]')?.addEventListener('click', () => {
      closeModal();
      resolve(false);
    });
    modal.querySelector('[data-confirm-ok]')?.addEventListener('click', () => {
      closeModal();
      resolve(true);
    });
    modal.querySelector('[data-modal-close]')?.addEventListener('click', () => resolve(false), { once: true });
  });
}

export function copyToClipboard(value) {
  if (!value) {
    return Promise.resolve(false);
  }
  if (navigator.clipboard && window.isSecureContext) {
    return navigator.clipboard.writeText(value).then(() => true).catch(() => false);
  }
  const textarea = document.createElement('textarea');
  textarea.value = value;
  textarea.style.position = 'fixed';
  textarea.style.opacity = '0';
  document.body.append(textarea);
  textarea.select();
  const copied = document.execCommand('copy');
  textarea.remove();
  return Promise.resolve(copied);
}

export function detailList(items) {
  return `<dl class="detail-list">${items.map(([label, value]) => `
    <div><dt>${escapeHtml(label)}</dt><dd>${value}</dd></div>
  `).join('')}</dl>`;
}

export function roleBadgeClass(role) {
  if (role === 'MODERATOR') {
    return 'pill pill--warning';
  }
  if (role === 'ORGANIZER') {
    return 'pill pill--accent';
  }
  return 'pill pill--success';
}

export { formatShortDateTime };

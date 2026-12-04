import { api } from '../api.js';
import {
  escapeHtml,
  formatDateTime,
  formatNumber,
  initials,
  pointsLabel,
  roleLabel,
} from '../helpers.js';
import { copyToClipboard, emptyState, icon, loadingBlock, statCard, toast } from '../ui.js';

const LEDGER_LABELS = {
  ACCRUAL: 'Начисление за мероприятие',
  REDEMPTION: 'Обмен на награду',
  REVOCATION: 'Изъятие баллов',
};

const REGISTRATION_LABELS = {
  REGISTERED: 'Запись активна',
  CANCELLED: 'Запись отменена',
  CHECKED_IN: 'Участие подтверждено',
};

function participationPanel(participations) {
  if (participations.length === 0) {
    return emptyState('Пока нет участий', 'Найдите мероприятие в каталоге и подтвердите участие.', '<a class="btn btn--accent" href="#/catalog">Перейти в каталог</a>');
  }
  return `
    <div class="account-list">
      ${participations.map((item) => `
        <a class="account-item" href="#/catalog/${encodeURIComponent(item.eventId)}">
          <span>
            <span class="account-item__title">${escapeHtml(item.eventTitle || 'Мероприятие')}</span>
            <span class="account-item__meta">${escapeHtml(formatDateTime(item.createdAt))} · версия ${item.eventVersion}</span>
          </span>
          <span class="account-item__amount is-plus">+${escapeHtml(pointsLabel(item.pointsAccrued))}</span>
        </a>
      `).join('')}
    </div>
  `;
}

function registrationsPanel(registrations) {
  if (registrations.length === 0) {
    return emptyState('Записей пока нет', 'Запишитесь на очное мероприятие заранее.', '<a class="btn btn--accent" href="#/catalog">Найти мероприятие</a>');
  }
  return `
    <div class="account-list">
      ${registrations.map((item) => `
        <a class="account-item" href="#/catalog/${encodeURIComponent(item.eventId)}">
          <span>
            <span class="account-item__title">${escapeHtml(item.eventTitle || 'Мероприятие')}</span>
            <span class="account-item__meta">${escapeHtml(REGISTRATION_LABELS[item.status] ?? item.status)} · ${escapeHtml(formatDateTime(item.registeredAt))}</span>
          </span>
          <span class="pill ${item.status === 'CHECKED_IN' ? 'pill--success' : item.status === 'CANCELLED' ? 'pill--danger' : 'pill--accent'}">${escapeHtml(REGISTRATION_LABELS[item.status] ?? item.status)}</span>
        </a>
      `).join('')}
    </div>
  `;
}

function ledgerPanel(ledger) {
  if (ledger.entries.length === 0) {
    return emptyState('История пока пуста', 'Баллы появятся здесь после первого подтверждённого участия.');
  }
  return `
    <div class="account-list">
      ${ledger.entries.slice().reverse().map((entry) => {
        const positive = entry.amount > 0;
        return `
          <div class="account-item">
            <span>
              <span class="account-item__title">${escapeHtml(LEDGER_LABELS[entry.type] ?? entry.type)}</span>
              <span class="account-item__meta">${escapeHtml(formatDateTime(entry.createdAt))}${entry.eventId ? ` · ${escapeHtml(entry.eventId)}` : ''}${entry.rewardId ? ` · ${escapeHtml(entry.rewardId)}` : ''}</span>
            </span>
            <span class="account-item__amount ${positive ? 'is-plus' : 'is-minus'}">${positive ? '+' : ''}${formatNumber(entry.amount)}</span>
          </div>
        `;
      }).join('')}
    </div>
  `;
}

function rewardsPanel(issues) {
  if (issues.length === 0) {
    return emptyState('Наград пока нет', 'Обменяйте баллы на промокод или сертификат.', '<a class="btn btn--accent" href="#/rewards">Перейти к наградам</a>');
  }
  return `
    <div class="account-list">
      ${issues.map((issue) => {
        const code = issue.code || issue.qrPayload || '';
        return `
          <div class="account-item">
            <span>
              <span class="account-item__title">${escapeHtml(issue.title)}</span>
              <span class="account-item__meta">${escapeHtml(formatDateTime(issue.createdAt))} · ${escapeHtml(pointsLabel(issue.cost))}</span>
              ${code ? `<span class="account-item__meta mono" style="margin-top:4px">${escapeHtml(code)}</span>` : ''}
            </span>
            <span class="row" style="gap:6px">
              ${code ? `<button class="btn btn--secondary btn--small" type="button" data-copy="${escapeHtml(code)}">${icon('copy', 16)} Код</button>` : ''}
            </span>
          </div>
        `;
      }).join('')}
    </div>
  `;
}

export async function renderAccount(ctx) {
  if (!ctx.me.permissions.includes('EVENT_PARTICIPATE')) {
    document.querySelector('[data-view]').innerHTML = `
      <div class="access-note">
        <h2>Личный кабинет доступен жителям</h2>
        <p>Текущая демо-роль — «${escapeHtml(roleLabel(ctx.me.role))}». Переключите пользователя на жителя, чтобы увидеть баллы, участия и награды.</p>
      </div>
    `;
    return;
  }

  const view = document.querySelector('[data-view]');
  view.innerHTML = loadingBlock('Загружаем личный кабинет…');

  let participations;
  let ledger;
  let rewards;
  try {
    [participations, ledger, rewards] = await Promise.all([
      api('/me/participations'),
      api('/me/ledger'),
      api('/me/rewards'),
    ]);
  } catch (error) {
    view.innerHTML = emptyState('Не удалось загрузить кабинет', error.message);
    return;
  }

  const participationItems = Array.isArray(participations?.participations) ? participations.participations : [];
  const registrationItems = Array.isArray(participations?.registrations) ? participations.registrations : [];
  const ledgerItems = Array.isArray(ledger?.entries) ? ledger.entries : [];
  const issues = Array.isArray(rewards?.items) ? rewards.items : [];
  const balance = Number(ledger?.balance ?? ctx.me.balance) || 0;

  view.innerHTML = `
    <div class="page-head">
      <div>
        <h1>Мой кабинет</h1>
        <p>Ваши участия, история баллов и полученные награды.</p>
      </div>
      <a class="btn btn--secondary" href="#/catalog">${icon('calendar', 18)} Найти мероприятие</a>
    </div>

    <div class="profile-grid">
      <aside class="profile-card">
        <div class="profile-card__avatar">${escapeHtml(initials(ctx.me.displayName))}</div>
        <h1>${escapeHtml(ctx.me.displayName)}</h1>
        <div class="profile-card__login">@${escapeHtml(ctx.me.login)} · ${escapeHtml(roleLabel(ctx.me.role))}</div>
        <div class="profile-balance">
          <span class="profile-balance__icon">${icon('coins', 24)}</span>
          <span>
            <span class="profile-balance__value">${formatNumber(balance)}</span>
            <span class="profile-balance__label">${escapeHtml(pointsLabel(balance))}</span>
          </span>
        </div>
        <div class="row" style="margin-top:16px">
          ${statCard('участий', participationItems.length, 'check')}
          ${statCard('наград', issues.length, 'gift')}
        </div>
        <div class="profile-limits">
          <div class="limit-row"><span>Лимит баллов за мероприятие</span><strong>${formatNumber(ctx.me.limits?.maxPointsPerEvent)}</strong></div>
          <div class="limit-row"><span>Лимит мероприятий в день</span><strong>${formatNumber(ctx.me.limits?.maxEventsPerDay)}</strong></div>
        </div>
      </aside>

      <section>
        <div class="account-tabs" data-account-tabs>
          <button type="button" class="is-active" data-tab="participations">Участия</button>
          <button type="button" data-tab="registrations">Мои записи</button>
          <button type="button" data-tab="ledger">История баллов</button>
          <button type="button" data-tab="rewards">Мои награды</button>
        </div>
        <div class="account-panel" data-tab-panel="participations">${participationPanel(participationItems)}</div>
        <div class="account-panel" data-tab-panel="registrations" hidden>${registrationsPanel(registrationItems)}</div>
        <div class="account-panel" data-tab-panel="ledger" hidden>${ledgerPanel({ entries: ledgerItems })}</div>
        <div class="account-panel" data-tab-panel="rewards" hidden>${rewardsPanel(issues)}</div>
      </section>
    </div>
  `;

  const tabs = view.querySelector('[data-account-tabs]');
  tabs?.addEventListener('click', (event) => {
    const button = event.target.closest('[data-tab]');
    if (!button) {
      return;
    }
    tabs.querySelectorAll('[data-tab]').forEach((item) => item.classList.toggle('is-active', item === button));
    view.querySelectorAll('[data-tab-panel]').forEach((panel) => {
      panel.hidden = panel.dataset.tabPanel !== button.dataset.tab;
    });
  });

  view.querySelectorAll('[data-copy]').forEach((button) => {
    button.addEventListener('click', async () => {
      const copied = await copyToClipboard(button.dataset.copy);
      toast(copied ? 'Код скопирован' : 'Не удалось скопировать', copied ? 'success' : 'error');
    });
  });
}

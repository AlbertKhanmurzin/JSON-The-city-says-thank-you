import { api } from '../api.js';
import { escapeHtml, formatNumber, pointsLabel, truncate } from '../helpers.js';
import {
  confirmDialog,
  copyToClipboard,
  emptyState,
  icon,
  loadingBlock,
  openModal,
  statCard,
  toast,
} from '../ui.js';

const TYPE_NAMES = {
  PROMO_CODE: 'Промокод',
  CERTIFICATE: 'Сертификат',
};

function rewardCard(reward, ctx) {
  const canRedeem = ctx.me.permissions.includes('REWARD_REDEEM');
  const balance = Number(ctx.me.balance) || 0;
  const outOfStock = Number(reward.stock) <= 0;
  const notEnough = balance < reward.cost;
  const disabled = !canRedeem || outOfStock || notEnough;
  let reason = '';
  if (!canRedeem) {
    reason = 'Обмен доступен жителям';
  } else if (outOfStock) {
    reason = 'Награда закончилась';
  } else if (notEnough) {
    reason = `Не хватает ${pointsLabel(reward.cost - balance)}`;
  }

  return `
    <article class="reward-card">
      <div class="reward-card__head">
        <span class="reward-card__icon">${icon(reward.type === 'CERTIFICATE' ? 'star' : 'gift', 24)}</span>
        <span class="pill">${escapeHtml(TYPE_NAMES[reward.type] ?? reward.type)}</span>
      </div>
      <div>
        <h3 class="reward-card__title">${escapeHtml(reward.title)}</h3>
        <p class="reward-card__text">${escapeHtml(truncate(reward.description, 140))}</p>
      </div>
      <div class="reward-card__footer">
        <span class="reward-cost">
          <span class="reward-cost__value">${formatNumber(reward.cost)}</span>
          <span class="reward-cost__label">${escapeHtml(pointsLabel(reward.cost))} · остаток ${formatNumber(reward.stock)}</span>
        </span>
        <button class="btn btn--accent btn--small" type="button"
          data-redeem="${escapeHtml(reward.id)}"
          ${disabled ? 'disabled' : ''}>
          ${outOfStock ? 'Нет в наличии' : 'Обменять'}
        </button>
      </div>
      ${reason ? `<div class="tiny muted">${escapeHtml(reason)}</div>` : ''}
    </article>
  `;
}

function showIssued(issue) {
  const code = issue.code || issue.qrPayload;
  openModal({
    title: 'Награда получена',
    subtitle: issue.title,
    body: `
      <div class="stack">
        <div class="alert alert--success"><strong>${icon('check', 16)} Готово</strong>Награда добавлена в раздел «Мои награды».</div>
        <div class="issued-code">
          <div class="muted tiny">${issue.code ? 'Ваш промокод' : 'QR-код сертификата'}</div>
          <div class="issued-code__value">${escapeHtml(code ?? '—')}</div>
        </div>
        <div class="muted small">Стоимость: ${escapeHtml(pointsLabel(issue.cost))}. Новый баланс: ${formatNumber(issue.newBalance)}.</div>
      </div>
    `,
    footer: `
      <div class="row" style="justify-content:flex-end">
        <button class="btn btn--secondary" type="button" data-copy-code>${icon('copy', 18)} Скопировать</button>
        <a class="btn btn--accent" href="#/me">Мои награды</a>
      </div>
    `,
  });
  document.querySelector('[data-copy-code]')?.addEventListener('click', async () => {
    const copied = await copyToClipboard(code);
    toast(copied ? 'Скопировано' : 'Не удалось скопировать', copied ? 'success' : 'error');
  });
}

export async function renderRewards(ctx) {
  const view = document.querySelector('[data-view]');
  view.innerHTML = loadingBlock('Загружаем награды…');

  let page;
  try {
    page = await api('/rewards?size=100');
  } catch (error) {
    view.innerHTML = emptyState('Не удалось загрузить награды', error.message);
    return;
  }

  const rewards = Array.isArray(page?.items) ? page.items : [];
  const canRedeem = ctx.me.permissions.includes('REWARD_REDEEM');
  const available = rewards.filter((reward) => Number(reward.stock) > 0).length;

  view.innerHTML = `
    <div class="page-head">
      <div>
        <h1>Награды</h1>
        <p>Обменивайте баллы на промокоды и сертификаты от города и партнёров. Баллы начисляются за подтверждённое участие в мероприятиях.</p>
      </div>
      ${canRedeem ? `<div class="row">${statCard('баллов на счету', formatNumber(ctx.me.balance), 'coins')}</div>` : ''}
    </div>
    ${canRedeem && Number(ctx.me.balance) < 25 ? '<div class="alert alert--warning" style="margin-bottom:16px"><strong>Пока мало баллов</strong>Участвуйте в мероприятиях — баллы начисляются автоматически после подтверждения участия.</div>' : ''}
    <div class="row" style="margin-bottom:16px">
      <span class="pill pill--accent">${available} ${available === 1 ? 'награда доступна' : 'наград доступно'}</span>
      <span class="pill">${rewards.length} всего</span>
    </div>
    ${rewards.length === 0
      ? emptyState('Наград пока нет', 'Загляните позже — город готовит новые подарки.')
      : `<div class="rewards-grid">${rewards.map((reward) => rewardCard(reward, ctx)).join('')}</div>`}
  `;

  view.querySelectorAll('[data-redeem]').forEach((button) => {
    button.addEventListener('click', async () => {
      const reward = rewards.find((item) => item.id === button.dataset.redeem);
      if (!reward) {
        return;
      }
      const confirmed = await confirmDialog({
        title: 'Обменять баллы?',
        message: `Списать ${pointsLabel(reward.cost)} и получить награду «${reward.title}»?`,
        confirmLabel: 'Обменять',
      });
      if (!confirmed) {
        return;
      }
      button.disabled = true;
      try {
        const issue = await api(`/rewards/${encodeURIComponent(reward.id)}/redeem`, {
          method: 'POST',
          body: { idempotencyKey: `web-redeem-${reward.id}-${Date.now()}` },
        });
        await ctx.refreshMe();
        showIssued(issue);
        await renderRewards(ctx);
      } catch (error) {
        toast(error.message, 'error');
        button.disabled = false;
      }
    });
  });
}

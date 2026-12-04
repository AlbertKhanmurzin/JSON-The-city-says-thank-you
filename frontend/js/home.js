const menuToggle = document.querySelector('[data-menu-toggle]');
const menuPanel = document.querySelector('[data-menu-panel]');

if (menuToggle && menuPanel) {
  const closeMenu = () => {
    menuPanel.hidden = true;
    menuToggle.setAttribute('aria-expanded', 'false');
  };

  menuToggle.addEventListener('click', (event) => {
    event.stopPropagation();
    const willOpen = menuPanel.hidden;
    menuPanel.hidden = !willOpen;
    menuToggle.setAttribute('aria-expanded', String(willOpen));
  });

  document.addEventListener('click', (event) => {
    if (!menuPanel.hidden && !menuPanel.contains(event.target)) {
      closeMenu();
    }
  });

  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') {
      closeMenu();
    }
  });
}

const toastStack = document.querySelector('[data-toast-stack]');

function showToast(message) {
  if (!toastStack) {
    return;
  }
  const toast = document.createElement('div');
  toast.className = 'toast';
  toast.innerHTML = '<span class="toast__dot"></span><span></span>';
  toast.lastElementChild.textContent = message;
  toastStack.append(toast);
  window.setTimeout(() => toast.remove(), 4200);
}

const addressForm = document.querySelector('[data-address-form]');

if (addressForm) {
  addressForm.addEventListener('submit', (event) => {
    event.preventDefault();
    const address = addressForm.querySelector('input')?.value.trim();
    if (!address) {
      showToast('Введите адрес дома, чтобы найти информацию о доме');
      return;
    }
    showToast('Поиск по адресам доступен на портале «Моя Казань». А сервис «Город говорит спасибо» уже открыт по кнопке в баннере.');
  });
}

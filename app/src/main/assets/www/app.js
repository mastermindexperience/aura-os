(() => {
  'use strict';

  const DEFAULT_CONFIG = {
    widgetType: 'clock',
    theme: 'liquid_glass',
    accent: '#0A84FF',
    clockStyle: 'analog',
    use24h: true,
    showBattery: true,
    note: 'Focus • Zero Drain Mode',
    islandEnabled: false,
    homeBarEnabled: false,
    updateRepo: 'mastermindexperience/aura-os',
    dockTheme: 'liquid_glass',
    dockApps: [],
    iconPack: 'ios26',
    customLabels: {},
    hiddenApps: [],
    autoKeepWallpaper: true,
    tendiesParticles: true,
    gridCols: 4,
    iconSizeDp: 58,
    hideIconLabels: false,
    dockStyle: 'pill',
    headerWidget: 'none',
    wallpaperDim: 0,
    islandStyle: 'ios'
  };

  const MOCK_APPS = [
    { pkg: 'com.google.android.dialer', label: 'Телефон', icon: '' },
    { pkg: 'org.telegram.messenger', label: 'Telegram', icon: '' },
    { pkg: 'com.android.chrome', label: 'Chrome', icon: '' },
    { pkg: 'com.android.camera2', label: 'Камера', icon: '' },
    { pkg: 'com.google.android.apps.bard', label: 'Gemini', icon: '' }
  ];
  let installedApps = [];
  let activeDockSlot = 0;

  let state = { ...DEFAULT_CONFIG };
  let telemetry = {
    isRoot: false,
    device: 'Infinix Note 30 Pro',
    rom: 'Project Infinity X',
    batteryPct: 86,
    batteryTemp: 33.4,
    isCharging: false,
    ramUsedGb: '4.1',
    ramTotalGb: '8.0',
    ramPct: 51,
    activeWidgets: 0
  };

  const hasBridge = () => typeof window.AndroidBridge !== 'undefined';

  function loadInstalledApps() {
    if (hasBridge() && typeof window.AndroidBridge.getInstalledApps === 'function') {
      try {
        installedApps = JSON.parse(window.AndroidBridge.getInstalledApps()) || [];
      } catch (_) {
        installedApps = [...MOCK_APPS];
      }
    } else {
      installedApps = [...MOCK_APPS];
    }
  }

  function loadInitialState() {
    loadInstalledApps();
    if (hasBridge()) {
      try {
        const raw = window.AndroidBridge.getConfig();
        if (raw) state = { ...DEFAULT_CONFIG, ...JSON.parse(raw) };
      } catch (e) {
        console.warn('Bridge getConfig failed:', e);
      }
      refreshTelemetry();
    } else {
      try {
        const saved = localStorage.getItem('auraos_config');
        if (saved) state = { ...DEFAULT_CONFIG, ...JSON.parse(saved) };
      } catch (_) {}
      renderTelemetry();
    }
  }

  function refreshTelemetry() {
    if (hasBridge()) {
      try {
        const raw = window.AndroidBridge.getTelemetry();
        if (raw) telemetry = { ...telemetry, ...JSON.parse(raw) };
      } catch (e) {
        console.warn('Telemetry failed:', e);
      }
    }
    renderTelemetry();
  }

  function showToast(msg) {
    const toast = document.getElementById('toast');
    toast.textContent = msg;
    toast.hidden = false;
    clearTimeout(showToast._t);
    showToast._t = setTimeout(() => { toast.hidden = true; }, 2600);
  }

  // Elements
  const liveWidget = document.getElementById('live-widget');
  const sizeBadge = document.getElementById('preview-size-badge');
  const noteInput = document.getElementById('opt-note');
  const chk24h = document.getElementById('opt-24h');
  const chkShowBat = document.getElementById('opt-show-bat');
  const chkIsland = document.getElementById('opt-island');
  const chkHomeBar = document.getElementById('opt-homebar');
  const chkAutoWp = document.getElementById('opt-auto-wallpaper');
  const chkParticles = document.getElementById('opt-tendies-particles');
  const chkHideLabels = document.getElementById('opt-hide-labels');
  const repoInput = document.getElementById('opt-update-repo');
  const clockStyleRow = document.getElementById('clock-style-row');
  const dockConfigCard = document.getElementById('dock-config-card');
  const appearanceCard = document.getElementById('opt-note').closest('.card');

  function syncControlsFromState() {
    document.querySelectorAll('#widget-type-group [data-widget]').forEach(btn => {
      btn.classList.toggle('is-active', btn.dataset.widget === state.widgetType);
    });
    document.querySelectorAll('#theme-group [data-theme]').forEach(btn => {
      btn.classList.toggle('is-active', btn.dataset.theme === state.theme);
    });
    document.querySelectorAll('#dock-theme-group [data-dock-theme]').forEach(btn => {
      btn.classList.toggle('is-active', btn.dataset.dockTheme === state.dockTheme);
    });
    document.querySelectorAll('#icon-pack-group [data-iconpack]').forEach(btn => {
      btn.classList.toggle('is-active', btn.dataset.iconpack === state.iconPack);
    });
    document.querySelectorAll('#grid-cols-group [data-gridcols]').forEach(btn => {
      btn.classList.toggle('is-active', Number(btn.dataset.gridcols) === Number(state.gridCols || 4));
    });
    document.querySelectorAll('#icon-size-group [data-iconsize]').forEach(btn => {
      btn.classList.toggle('is-active', Number(btn.dataset.iconsize) === Number(state.iconSizeDp || 58));
    });
    document.querySelectorAll('#dock-style-group [data-dockstyle]').forEach(btn => {
      btn.classList.toggle('is-active', btn.dataset.dockstyle === (state.dockStyle || 'pill'));
    });
    document.querySelectorAll('#header-widget-group [data-headerwidget]').forEach(btn => {
      btn.classList.toggle('is-active', btn.dataset.headerwidget === (state.headerWidget || 'none'));
    });
    document.querySelectorAll('#wallpaper-dim-group [data-wpdim]').forEach(btn => {
      btn.classList.toggle('is-active', Number(btn.dataset.wpdim) === Number(state.wallpaperDim || 0));
    });
    document.querySelectorAll('#island-style-group [data-islandstyle]').forEach(btn => {
      btn.classList.toggle('is-active', btn.dataset.islandstyle === (state.islandStyle || 'ios'));
    });
    document.querySelectorAll('#accent-group [data-color]').forEach(btn => {
      btn.classList.toggle('is-active', btn.dataset.color.toUpperCase() === state.accent.toUpperCase());
    });
    document.querySelectorAll('#clock-style-group [data-cstyle]').forEach(btn => {
      btn.classList.toggle('is-active', btn.dataset.cstyle === state.clockStyle);
    });
    chk24h.checked = !!state.use24h;
    chkShowBat.checked = !!state.showBattery;
    chkIsland.checked = !!state.islandEnabled;
    chkHomeBar.checked = !!state.homeBarEnabled;
    if (chkAutoWp) chkAutoWp.checked = state.autoKeepWallpaper !== false;
    if (chkParticles) chkParticles.checked = state.tendiesParticles !== false;
    if (chkHideLabels) chkHideLabels.checked = !!state.hideIconLabels;
    noteInput.value = state.note || '';
    repoInput.value = state.updateRepo || '';
    if (hasBridge() && typeof window.AndroidBridge.getAppVersion === 'function') {
      document.getElementById('app-ver-pill').textContent = `v${window.AndroidBridge.getAppVersion()}`;
    }
    const isDock = state.widgetType === 'dock';
    dockConfigCard.hidden = !isDock;
    appearanceCard.hidden = isDock;
    clockStyleRow.hidden = state.widgetType !== 'clock';
    const hiddenCount = Array.isArray(state.hiddenApps) ? state.hiddenApps.length : 0;
    document.getElementById('btn-hidden-apps').textContent = `Скрытые приложения (${hiddenCount})`;
    renderDockSlots();
    renderWidgetPreview();
  }

  function findAppInfo(pkg) {
    return installedApps.find(a => a.pkg === pkg) || { pkg, label: pkg ? pkg.split('.').pop() : 'Пусто', icon: '' };
  }

  function renderDockSlots() {
    const grid = document.getElementById('dock-slots-grid');
    const previewRow = document.getElementById('dock-preview-row');
    grid.innerHTML = '';
    previewRow.innerHTML = '';
    const apps = Array.isArray(state.dockApps) ? state.dockApps : [];

    for (let i = 0; i < 4; i++) {
      const pkg = apps[i] || '';
      const info = pkg ? findAppInfo(pkg) : { pkg: '', label: `+ Слот ${i + 1}`, icon: '' };

      // Slot editor button
      const slotBtn = document.createElement('button');
      slotBtn.type = 'button';
      slotBtn.className = 'dock-slot-btn';
      slotBtn.dataset.slot = String(i);
      if (info.icon) {
        const img = document.createElement('img');
        img.src = info.icon;
        img.alt = '';
        slotBtn.appendChild(img);
      } else {
        const ph = document.createElement('span');
        ph.textContent = pkg ? info.label.slice(0, 2).toUpperCase() : '+';
        slotBtn.appendChild(ph);
      }
      const lbl = document.createElement('span');
      lbl.textContent = info.label;
      slotBtn.appendChild(lbl);
      grid.appendChild(slotBtn);

      // Live dock preview icon (only show filled slots, or first 4 placeholders if all empty)
      if (pkg || (apps.length === 0 && i < 4)) {
        const pBtn = document.createElement('button');
        pBtn.type = 'button';
        pBtn.className = 'dock-preview-icon';
        pBtn.dataset.slot = String(i);
        pBtn.setAttribute('aria-label', info.label);
        if (info.icon) {
          const pImg = document.createElement('img');
          pImg.src = info.icon;
          pImg.alt = '';
          pBtn.appendChild(pImg);
        } else {
          pBtn.textContent = (info.label || '?').slice(0, 2).toUpperCase();
        }
        previewRow.appendChild(pBtn);
      }
    }
  }

  function renderWidgetPreview() {
    const isWide = state.widgetType === 'stack';
    const isDock = state.widgetType === 'dock';
    liveWidget.dataset.type = state.widgetType;
    liveWidget.dataset.theme = isDock ? state.dockTheme : state.theme;
    liveWidget.dataset.size = isDock ? '4x1' : (isWide ? '4x2' : '2x2');
    liveWidget.style.setProperty('--w-accent', state.accent);
    document.documentElement.style.setProperty('--accent', state.accent);

    sizeBadge.textContent = isDock ? '4×1 • iOS Док' : (isWide ? '4×2 • Широкий стек' : '2×2 • Квадратный');

    const views = {
      clock: document.getElementById('w-view-clock'),
      battery: document.getElementById('w-view-battery'),
      calendar: document.getElementById('w-view-calendar'),
      stack: document.getElementById('w-view-stack'),
      dock: document.getElementById('w-view-dock')
    };
    Object.entries(views).forEach(([key, el]) => {
      el.hidden = key !== state.widgetType;
    });

    const digitalEl = document.getElementById('w-clock-digital');
    const analogEl = document.getElementById('w-clock-analog');
    digitalEl.hidden = state.clockStyle !== 'digital';
    analogEl.hidden = state.clockStyle !== 'analog';

    document.getElementById('w-clock-bat').hidden = !state.showBattery;
    document.getElementById('w-cal-note').textContent = state.note || 'Без заметок';
    document.getElementById('w-stack-note').textContent = state.note || 'Focus • Zero Drain';
    updateClockDigits();
  }

  function updateClockDigits() {
    const now = new Date();
    const days = ['ВОСКРЕСЕНЬЕ', 'ПОНЕДЕЛЬНИК', 'ВТОРНИК', 'СРЕДА', 'ЧЕТВЕРГ', 'ПЯТНИЦА', 'СУББОТА'];
    const months = ['янв.', 'февр.', 'марта', 'апр.', 'мая', 'июня', 'июля', 'авг.', 'сент.', 'окт.', 'нояб.', 'дек.'];
    const monthsFull = ['Январь', 'Февраль', 'Март', 'Апрель', 'Май', 'Июнь', 'Июль', 'Август', 'Сентябрь', 'Октябрь', 'Ноябрь', 'Декабрь'];

    let h = now.getHours();
    const m = String(now.getMinutes()).padStart(2, '0');
    const s = now.getSeconds();
    if (!state.use24h) {
      h = h % 12 || 12;
    }
    const hh = String(h).padStart(2, '0');
    const timeStr = `${hh}:${m}`;

    document.getElementById('w-clock-time').textContent = timeStr;
    document.getElementById('w-analog-label').textContent = timeStr;
    document.getElementById('w-stack-time').textContent = timeStr;

    const dayName = days[now.getDay()];
    const dateNum = now.getDate();
    document.getElementById('w-clock-tag').textContent = dayName;
    document.getElementById('w-clock-date').textContent = `${dateNum} ${months[now.getMonth()]} • ${state.note || 'AuraOS'}`;

    document.getElementById('w-cal-weekday').textContent = dayName;
    document.getElementById('w-cal-day').textContent = String(dateNum);
    document.getElementById('w-cal-month').textContent = months[now.getMonth()].toUpperCase();
    document.getElementById('w-stack-day').textContent = `${dayName}, ${dateNum} ${months[now.getMonth()].toUpperCase()}`;

    // Analog hands
    const hourDeg = ((now.getHours() % 12) + now.getMinutes() / 60) * 30;
    const minDeg = (now.getMinutes() + s / 60) * 6;
    const secDeg = s * 6;
    document.getElementById('hand-hour').style.transform = `rotate(${hourDeg}deg)`;
    document.getElementById('hand-min').style.transform = `rotate(${minDeg}deg)`;
    document.getElementById('hand-sec').style.transform = `rotate(${secDeg}deg)`;
  }

  function renderTelemetry() {
    document.getElementById('device-subtitle').textContent = `${telemetry.device} • ${telemetry.rom}`;
    const rootPill = document.getElementById('root-pill');
    if (telemetry.isRoot) {
      rootPill.textContent = 'Root: активен';
      rootPill.classList.add('is-root');
    } else {
      rootPill.textContent = hasBridge() ? 'Без Root (обычный)' : 'Превью (ПК)';
      rootPill.classList.remove('is-root');
    }

    const pct = Math.max(0, Math.min(100, Number(telemetry.batteryPct) || 0));
    document.getElementById('w-clock-bat').textContent = `${pct}%`;
    document.getElementById('w-bat-pct').textContent = `${pct}%`;
    document.getElementById('w-bat-state').textContent = telemetry.isCharging ? '⚡ Зарядка' : '●';
    document.getElementById('w-bat-meta').textContent = `${telemetry.batteryTemp}°C • RAM ${telemetry.ramUsedGb}/${telemetry.ramTotalGb} GB`;
    document.getElementById('w-stack-bat').textContent = `${pct}%`;
    document.getElementById('w-stack-ram').textContent = `${telemetry.ramPct}%`;

    const offset = 201 - (201 * pct) / 100;
    document.getElementById('bat-ring-fg').style.strokeDashoffset = String(offset);

    document.getElementById('stat-bat-level').textContent = `${pct}%`;
    document.getElementById('stat-bat-temp').textContent = `${telemetry.batteryTemp}°C • ${telemetry.isCharging ? 'Заряжается' : 'Разряд'}`;
    document.getElementById('stat-ram').textContent = `${telemetry.ramUsedGb} / ${telemetry.ramTotalGb} GB`;
    document.getElementById('stat-ram-pct').textContent = `Занято ${telemetry.ramPct}%`;
    document.getElementById('stat-widgets-count').textContent = String(telemetry.activeWidgets || 0);
  }

  function saveState(notify = true) {
    if (hasBridge()) {
      window.AndroidBridge.saveConfig(JSON.stringify(state));
      if (notify) showToast('Виджеты обновлены на рабочем столе');
    } else {
      localStorage.setItem('auraos_config', JSON.stringify(state));
      if (notify) showToast('Конфиг сохранён (превью)');
    }
  }

  // Event bindings
  document.getElementById('widget-type-group').addEventListener('click', e => {
    const btn = e.target.closest('[data-widget]');
    if (!btn) return;
    state.widgetType = btn.dataset.widget;
    syncControlsFromState();
  });

  document.getElementById('theme-group').addEventListener('click', e => {
    const btn = e.target.closest('[data-theme]');
    if (!btn) return;
    state.theme = btn.dataset.theme;
    syncControlsFromState();
  });

  document.getElementById('dock-theme-group').addEventListener('click', e => {
    const btn = e.target.closest('[data-dock-theme]');
    if (!btn) return;
    state.dockTheme = btn.dataset.dockTheme;
    syncControlsFromState();
  });

  document.getElementById('icon-pack-group').addEventListener('click', e => {
    const btn = e.target.closest('[data-iconpack]');
    if (!btn) return;
    state.iconPack = btn.dataset.iconpack;
    syncControlsFromState();
    saveState(false);
    loadInstalledApps();
    renderDockSlots();
    showToast(
      state.iconPack === 'ios26' ? 'Включены иконки iOS 26 Стекло (Ч/Б)' :
      state.iconPack === 'nothing' ? 'Включены иконки Nothing OS' :
      state.iconPack === 'pixel' ? 'Включены иконки Pixel Material You' :
      state.iconPack === 'ios15' ? 'Включён пак иконок iOS 15' :
      'Включены системные иконки'
    );
  });

  function bindPillGroup(id, attr, stateKey, parseNum = false, msg = 'Обновлено') {
    const el = document.getElementById(id);
    if (!el) return;
    el.addEventListener('click', e => {
      const btn = e.target.closest(`[data-${attr}]`);
      if (!btn) return;
      const raw = btn.dataset[attr];
      state[stateKey] = parseNum ? Number(raw) : raw;
      syncControlsFromState();
      saveState(false);
      showToast(msg);
    });
  }
  bindPillGroup('grid-cols-group', 'gridcols', 'gridCols', true, 'Сетка рабочего стола обновлена');
  bindPillGroup('icon-size-group', 'iconsize', 'iconSizeDp', true, 'Размер иконок обновлён');
  bindPillGroup('dock-style-group', 'dockstyle', 'dockStyle', false, 'Стиль Дока обновлён');
  bindPillGroup('header-widget-group', 'headerwidget', 'headerWidget', false, 'Шапка рабочего стола обновлена');
  bindPillGroup('wallpaper-dim-group', 'wpdim', 'wallpaperDim', true, 'Затемнение обоев обновлено');
  bindPillGroup('island-style-group', 'islandstyle', 'islandStyle', false, 'Стиль Dynamic Island обновлён');

  if (chkAutoWp) {
    chkAutoWp.addEventListener('change', () => {
      state.autoKeepWallpaper = chkAutoWp.checked;
      saveState(false);
      showToast(chkAutoWp.checked ? 'Авто-возврат обоев MINECRAFT включён' : 'Авто-возврат обоев выключен');
    });
  }
  if (chkParticles) {
    chkParticles.addEventListener('change', () => {
      state.tendiesParticles = chkParticles.checked;
      saveState(false);
      showToast(chkParticles.checked ? 'Частицы тотема включены' : 'Частицы отключены');
    });
  }
  if (chkHideLabels) {
    chkHideLabels.addEventListener('change', () => {
      state.hideIconLabels = chkHideLabels.checked;
      saveState(false);
      showToast(chkHideLabels.checked ? 'Подписи под иконками скрыты' : 'Подписи иконок показаны');
    });
  }

  document.getElementById('btn-set-launcher').addEventListener('click', () => {
    if (hasBridge() && typeof window.AndroidBridge.setDefaultLauncher === 'function') {
      try {
        const res = JSON.parse(window.AndroidBridge.setDefaultLauncher());
        showToast(res.message || 'Выбери AuraOS');
      } catch (_) {
        showToast('Открой Настройки → Приложения по умолчанию → Главный экран');
      }
    } else {
      showToast('На телефоне назначит AuraOS лаунчером по умолчанию (через Root или системный диалог)');
    }
  });

  document.getElementById('btn-preview-launcher').addEventListener('click', () => {
    if (hasBridge() && typeof window.AndroidBridge.openLauncherPreview === 'function') {
      window.AndroidBridge.openLauncherPreview();
    } else {
      showToast('Открывает рабочий стол iOS 15 прямо на телефоне');
    }
  });

  // Hidden Apps Manager
  const hiddenDlg = document.getElementById('hidden-apps-dialog');
  const hiddenList = document.getElementById('hidden-apps-list');
  const hiddenEmpty = document.getElementById('hidden-apps-empty');

  function renderHiddenAppsList() {
    hiddenList.innerHTML = '';
    const hidden = Array.isArray(state.hiddenApps) ? state.hiddenApps : [];
    hiddenEmpty.hidden = hidden.length > 0;
    for (const pkg of hidden) {
      const info = findAppInfo(pkg);
      const row = document.createElement('button');
      row.type = 'button';
      row.className = 'app-pick-row';
      row.dataset.unhide = pkg;
      if (info.icon) {
        const img = document.createElement('img');
        img.src = info.icon;
        img.alt = '';
        row.appendChild(img);
      }
      const txt = document.createElement('span');
      txt.textContent = `${info.label} (нажми, чтобы вернуть)`;
      row.appendChild(txt);
      hiddenList.appendChild(row);
    }
  }

  document.getElementById('btn-hidden-apps').addEventListener('click', () => {
    renderHiddenAppsList();
    if (!hiddenDlg.open) hiddenDlg.showModal();
  });

  hiddenList.addEventListener('click', e => {
    const row = e.target.closest('[data-unhide]');
    if (!row) return;
    const pkg = row.dataset.unhide;
    state.hiddenApps = (state.hiddenApps || []).filter(p => p !== pkg);
    saveState(false);
    syncControlsFromState();
    renderHiddenAppsList();
    showToast('Приложение возвращено на рабочий стол');
  });

  // App Picker for iOS Dock
  const appPickerDialog = document.getElementById('app-picker-dialog');
  const appSearchInput = document.getElementById('app-search-input');
  const appPickerList = document.getElementById('app-picker-list');

  function renderAppPickerList(query = '') {
    appPickerList.innerHTML = '';
    const q = query.trim().toLowerCase();
    const filtered = installedApps.filter(a =>
      !q || a.label.toLowerCase().includes(q) || a.pkg.toLowerCase().includes(q)
    );
    for (const app of filtered) {
      const row = document.createElement('button');
      row.type = 'button';
      row.className = 'app-pick-row';
      row.dataset.pkg = app.pkg;
      if (app.icon) {
        const img = document.createElement('img');
        img.src = app.icon;
        img.alt = '';
        row.appendChild(img);
      }
      const txt = document.createElement('span');
      txt.textContent = app.label;
      row.appendChild(txt);
      appPickerList.appendChild(row);
    }
  }

  function openDockSlotPicker(slotIdx) {
    activeDockSlot = slotIdx;
    appSearchInput.value = '';
    renderAppPickerList('');
    if (!appPickerDialog.open) appPickerDialog.showModal();
  }

  document.getElementById('dock-slots-grid').addEventListener('click', e => {
    const btn = e.target.closest('[data-slot]');
    if (btn) openDockSlotPicker(Number(btn.dataset.slot));
  });
  document.getElementById('dock-preview-row').addEventListener('click', e => {
    const btn = e.target.closest('[data-slot]');
    if (btn) openDockSlotPicker(Number(btn.dataset.slot));
  });

  appSearchInput.addEventListener('input', () => renderAppPickerList(appSearchInput.value));

  appPickerList.addEventListener('click', e => {
    const row = e.target.closest('[data-pkg]');
    if (!row) return;
    if (!Array.isArray(state.dockApps)) state.dockApps = [];
    state.dockApps[activeDockSlot] = row.dataset.pkg;
    syncControlsFromState();
    appPickerDialog.close();
  });

  document.getElementById('btn-clear-slot').addEventListener('click', () => {
    if (!Array.isArray(state.dockApps)) state.dockApps = [];
    state.dockApps[activeDockSlot] = '';
    syncControlsFromState();
    appPickerDialog.close();
  });

  document.getElementById('accent-group').addEventListener('click', e => {
    const btn = e.target.closest('[data-color]');
    if (!btn) return;
    state.accent = btn.dataset.color;
    syncControlsFromState();
  });

  document.getElementById('clock-style-group').addEventListener('click', e => {
    const btn = e.target.closest('[data-cstyle]');
    if (!btn) return;
    state.clockStyle = btn.dataset.cstyle;
    syncControlsFromState();
  });

  chk24h.addEventListener('change', () => {
    state.use24h = chk24h.checked;
    updateClockDigits();
  });

  chkShowBat.addEventListener('change', () => {
    state.showBattery = chkShowBat.checked;
    renderWidgetPreview();
  });

  function toggleOverlayOption(key, checkbox, label) {
    if (checkbox.checked && hasBridge() && !window.AndroidBridge.hasOverlayPermission()) {
      checkbox.checked = false;
      state[key] = false;
      window.AndroidBridge.requestOverlayPermission();
      showToast('Выдай разрешение «Поверх других окон» и повтори');
      return;
    }
    state[key] = checkbox.checked;
    saveState(false);
    showToast(`${label}: ${checkbox.checked ? 'включён' : 'выключен'}`);
  }

  chkIsland.addEventListener('change', () => toggleOverlayOption('islandEnabled', chkIsland, 'Островок Gemini'));
  chkHomeBar.addEventListener('change', () => toggleOverlayOption('homeBarEnabled', chkHomeBar, 'Нижний бар iOS'));

  document.getElementById('btn-overlay-perm').addEventListener('click', () => {
    if (hasBridge()) {
      if (window.AndroidBridge.hasOverlayPermission()) {
        showToast('Разрешение «Поверх других окон» уже выдано');
      } else {
        window.AndroidBridge.requestOverlayPermission();
      }
    } else {
      showToast('Доступно на телефоне (SYSTEM_ALERT_WINDOW)');
    }
  });

  document.getElementById('btn-notif-perm').addEventListener('click', () => {
    if (hasBridge() && typeof window.AndroidBridge.hasNotificationAccess === 'function') {
      if (window.AndroidBridge.hasNotificationAccess()) {
        showToast('Доступ к уведомлениям уже включён для Островка');
      } else {
        window.AndroidBridge.requestNotificationAccess();
      }
    } else {
      showToast('На телефоне откроет доступ к уведомлениям для живого Островка');
    }
  });

  document.getElementById('btn-write-settings').addEventListener('click', () => {
    if (hasBridge() && typeof window.AndroidBridge.hasWriteSettings === 'function') {
      if (window.AndroidBridge.hasWriteSettings()) {
        showToast('Доступ к системной яркости уже выдан');
      } else {
        window.AndroidBridge.requestWriteSettings();
      }
    } else {
      showToast('На телефоне откроет разрешение WRITE_SETTINGS для Пункта управления');
    }
  });

  const timerBtn = document.getElementById('btn-island-timer');
  if (timerBtn) {
    timerBtn.addEventListener('click', () => {
      if (hasBridge() && typeof window.AndroidBridge.startIslandTimer === 'function') {
        if (!window.AndroidBridge.hasOverlayPermission()) {
          window.AndroidBridge.requestOverlayPermission();
          showToast('Сначала выдай разрешение «Поверх других окон»');
          return;
        }
        if (!state.islandEnabled) {
          state.islandEnabled = true;
          chkIsland.checked = true;
          saveState(false);
        }
        window.AndroidBridge.startIslandTimer(300);
        showToast('Таймер 5:00 запущен в Dynamic Island');
      } else {
        showToast('Запустит живой таймер 5:00 в Островке');
      }
    });
  }

  noteInput.addEventListener('input', () => {
    state.note = noteInput.value;
    renderWidgetPreview();
  });

  document.getElementById('btn-save-apply').addEventListener('click', () => saveState(true));

  document.getElementById('btn-pin-widget').addEventListener('click', () => {
    saveState(false);
    if (hasBridge()) {
      const ok = window.AndroidBridge.pinWidget(state.widgetType);
      showToast(ok ? 'Подтвердите добавление виджета' : 'Добавьте виджет через меню лаунчера');
    } else {
      showToast('На телефоне это закрепит виджет на рабочий стол');
    }
  });

  // Tabs
  const tabs = Array.from(document.querySelectorAll('[role="tab"]'));
  const panels = Array.from(document.querySelectorAll('[role="tabpanel"]'));

  function selectTab(tab) {
    const targetId = tab.dataset.tab;
    tabs.forEach(t => t.setAttribute('aria-selected', String(t === tab)));
    panels.forEach(p => {
      const active = p.id === targetId;
      p.hidden = !active;
      if (active) p.setAttribute('tabindex', '0');
      else p.removeAttribute('tabindex');
    });
    if (targetId === 'panel-battery') refreshTelemetry();
    if (targetId === 'panel-tweaks') refreshRootIsolationState();
  }

  tabs.forEach((tab, idx) => {
    tab.addEventListener('click', () => selectTab(tab));
    tab.addEventListener('keydown', e => {
      if (e.key === 'ArrowRight') selectTab(tabs[(idx + 1) % tabs.length]);
      if (e.key === 'ArrowLeft') selectTab(tabs[(idx - 1 + tabs.length) % tabs.length]);
    });
  });

  // Theme toggle for Studio UI
  document.getElementById('theme-toggle-btn').addEventListener('click', () => {
    const cur = document.documentElement.getAttribute('data-ui-theme');
    const next = cur === 'light' ? 'dark' : 'light';
    document.documentElement.setAttribute('data-ui-theme', next);
  });

  // Presets dialog
  const presetsDialog = document.getElementById('presets-dialog');
  document.getElementById('btn-presets').addEventListener('click', () => {
    if (!presetsDialog.open) presetsDialog.showModal();
  });
  // Fallback light-dismiss when closedby="any" is unsupported
  if (!('closedBy' in HTMLDialogElement.prototype)) {
    const outside = (e, d) => {
      const r = d.getBoundingClientRect();
      return e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom;
    };
    [presetsDialog, appPickerDialog].forEach(dlg => {
      let pressedOut = false;
      dlg.addEventListener('pointerdown', e => { pressedOut = outside(e, dlg); });
      dlg.addEventListener('pointerup', e => { if (pressedOut && outside(e, dlg)) dlg.close(); });
    });
  }

  const PRESETS = {
    'ios26-liquid': {
      widgetType: 'dock', theme: 'liquid_glass', dockTheme: 'liquid_glass', accent: '#FF9F0A',
      clockStyle: 'analog', iconPack: 'ios26', gridCols: 4, iconSizeDp: 58,
      dockStyle: 'pill', headerWidget: 'none', hideIconLabels: false, islandStyle: 'ios',
      note: 'iOS 26 Liquid Glass'
    },
    'nothing-os': {
      widgetType: 'clock', theme: 'oled', dockTheme: 'oled', accent: '#FF2A36',
      clockStyle: 'digital', iconPack: 'nothing', gridCols: 4, iconSizeDp: 58,
      dockStyle: 'floating', headerWidget: 'nothing_matrix', hideIconLabels: true, islandStyle: 'nothing',
      note: 'Nothing OS • Dot Matrix'
    },
    'pixel-you': {
      widgetType: 'stack', theme: 'liquid_glass', dockTheme: 'glass_dark', accent: '#0A84FF',
      clockStyle: 'digital', iconPack: 'pixel', gridCols: 5, iconSizeDp: 54,
      dockStyle: 'pill', headerWidget: 'pixel_glance', hideIconLabels: false, islandStyle: 'pixel',
      note: 'Pixel Material You'
    },
    'amoled-minimal': {
      widgetType: 'clock', theme: 'oled', dockTheme: 'oled', accent: '#0A84FF',
      clockStyle: 'digital', iconPack: 'ios26', gridCols: 4, iconSizeDp: 52,
      dockStyle: 'floating', headerWidget: 'none', hideIconLabels: true, islandStyle: 'ios',
      note: 'AMOLED • Zero Drain'
    },
    'cupertino-light': {
      widgetType: 'calendar', theme: 'light', dockTheme: 'glass_light', accent: '#FF375F',
      clockStyle: 'analog', iconPack: 'ios15', gridCols: 4, iconSizeDp: 58,
      dockStyle: 'pill', headerWidget: 'none', hideIconLabels: false, islandStyle: 'ios',
      note: 'Cupertino Light'
    }
  };

  presetsDialog.addEventListener('click', e => {
    const item = e.target.closest('[data-preset]');
    if (!item) return;
    const preset = PRESETS[item.dataset.preset];
    if (preset) {
      state = { ...state, ...preset };
      syncControlsFromState();
      presetsDialog.close();
      showToast('Пресет применён — нажми «Сохранить и обновить»');
    }
  });

  // Root Tweaks
  document.getElementById('panel-tweaks').addEventListener('click', e => {
    const btn = e.target.closest('[data-tweak]');
    if (!btn) return;
    const tweakId = btn.dataset.tweak;
    if (hasBridge()) {
      try {
        const res = JSON.parse(window.AndroidBridge.applyTweak(tweakId));
        showToast(res.message || (res.ok ? 'Твик применён' : 'Нужен Root-доступ'));
      } catch (_) {
        showToast('Ошибка выполнения твика');
      }
    } else {
      showToast(`Превью: твик "${tweakId}" выполняется через su на телефоне`);
    }
  });

  // Root Isolation / Magisk DenyList Manager
  const rootHideStatusEl = document.getElementById('root-hide-status');
  const rootHideModulesEl = document.getElementById('root-hide-modules');
  const btnOpenRootHide = document.getElementById('btn-open-root-hide');
  const btnOpenHma = document.getElementById('btn-open-hma');
  const rootHideDialog = document.getElementById('root-hide-dialog');
  const rootHideSearch = document.getElementById('root-hide-search');
  const rootHideList = document.getElementById('root-hide-list');
  const btnRootHideApply = document.getElementById('btn-root-hide-apply');

  let rootIsolationState = {
    hasRoot: false,
    rootType: 'none',
    zygiskEnabled: false,
    denyListEnforced: false,
    shamikoActive: false,
    hmaInstalled: false,
    hmaPackage: '',
    protectedApps: [],
    modules: []
  };
  let rootSelectedSet = new Set();
  let rootInitialSet = new Set();

  function updateRootApplyButton() {
    if (btnRootHideApply) {
      btnRootHideApply.textContent = `Применить защиту (${rootSelectedSet.size})`;
    }
  }

  function refreshRootIsolationState() {
    if (!rootHideStatusEl) return;
    if (!hasBridge() || typeof window.AndroidBridge.getRootIsolationState !== 'function') {
      rootHideStatusEl.textContent = 'На телефоне покажет статус Magisk / Zygisk / DenyList / Shamiko / HMA.';
      btnOpenRootHide.textContent = `Выбрать программы (${rootSelectedSet.size})`;
      return;
    }
    setTimeout(() => {
      try {
        const data = JSON.parse(window.AndroidBridge.getRootIsolationState());
        rootIsolationState = data;
        const prot = Array.isArray(data.protectedApps) ? data.protectedApps : [];
        rootSelectedSet = new Set(prot);
        rootInitialSet = new Set(prot);
        btnOpenRootHide.textContent = `Выбрать программы (${prot.length})`;

        if (!data.hasRoot) {
          rootHideStatusEl.textContent = 'Root-доступ не выдан (выдай права в Magisk / KernelSU).';
          rootHideModulesEl.textContent = '';
        } else {
          const rName = data.rootType === 'magisk'
            ? `Magisk ${data.magiskVer || ''}`.trim()
            : data.rootType === 'kernelsu' ? 'KernelSU' : data.rootType;
          const zyg = data.rootType === 'magisk' ? (data.zygiskEnabled ? 'Zygisk: Вкл' : 'Zygisk: Выкл') : '';
          const dl = data.rootType === 'magisk'
            ? (data.shamikoActive ? 'Shamiko: Активен' : (data.denyListEnforced ? 'DenyList: Вкл' : 'DenyList: Выкл'))
            : 'Изоляция модулей ROM';
          rootHideStatusEl.textContent = [rName, zyg, dl, `Скрыто: ${prot.length}`].filter(Boolean).join(' • ');

          const mods = Array.isArray(data.modules) ? data.modules : [];
          const hmaText = data.hmaInstalled ? 'Hide My Applist: установлен' : 'Hide My Applist: не найден';
          rootHideModulesEl.textContent = mods.length
            ? `${hmaText} • Модули: ${mods.join(', ')}`
            : hmaText;
        }
        if (btnOpenHma) {
          btnOpenHma.hidden = !data.hmaInstalled;
        }
      } catch (_) {
        rootHideStatusEl.textContent = 'Не удалось проверить статус Root-защиты';
      }
    }, 20);
  }

  function renderRootHideList(query = '') {
    if (!rootHideList) return;
    rootHideList.innerHTML = '';
    const q = query.trim().toLowerCase();
    const sorted = [...installedApps].sort((a, b) => {
      const as = rootSelectedSet.has(a.pkg) ? 0 : 1;
      const bs = rootSelectedSet.has(b.pkg) ? 0 : 1;
      if (as !== bs) return as - bs;
      return a.label.localeCompare(b.label);
    });
    const filtered = sorted.filter(a =>
      !q || a.label.toLowerCase().includes(q) || a.pkg.toLowerCase().includes(q)
    );
    for (const app of filtered) {
      const row = document.createElement('label');
      row.className = 'app-pick-row';
      row.style.justifyContent = 'space-between';

      const left = document.createElement('div');
      left.style.display = 'flex';
      left.style.alignItems = 'center';
      left.style.gap = '10px';
      left.style.minWidth = '0';

      if (app.icon) {
        const img = document.createElement('img');
        img.src = app.icon;
        img.alt = '';
        left.appendChild(img);
      }

      const txtWrap = document.createElement('div');
      txtWrap.style.minWidth = '0';
      const title = document.createElement('div');
      title.textContent = app.label;
      title.style.fontWeight = '600';
      title.style.overflow = 'hidden';
      title.style.textOverflow = 'ellipsis';
      title.style.whiteSpace = 'nowrap';
      const sub = document.createElement('div');
      sub.textContent = app.pkg;
      sub.style.fontSize = '0.72rem';
      sub.style.opacity = '0.65';
      sub.style.overflow = 'hidden';
      sub.style.textOverflow = 'ellipsis';
      sub.style.whiteSpace = 'nowrap';
      txtWrap.appendChild(title);
      txtWrap.appendChild(sub);
      left.appendChild(txtWrap);

      const cb = document.createElement('input');
      cb.type = 'checkbox';
      cb.checked = rootSelectedSet.has(app.pkg);
      cb.dataset.rootPkg = app.pkg;
      cb.addEventListener('change', () => {
        if (cb.checked) rootSelectedSet.add(app.pkg);
        else rootSelectedSet.delete(app.pkg);
        updateRootApplyButton();
      });

      row.appendChild(left);
      row.appendChild(cb);
      rootHideList.appendChild(row);
    }
    updateRootApplyButton();
  }

  document.getElementById('btn-refresh-root-hide').addEventListener('click', () => {
    refreshRootIsolationState();
    showToast('Статус Root-защиты обновлён');
  });

  btnOpenRootHide.addEventListener('click', () => {
    if (!installedApps.length) loadInstalledApps();
    rootHideSearch.value = '';
    renderRootHideList('');
    if (!rootHideDialog.open) rootHideDialog.showModal();
  });

  rootHideSearch.addEventListener('input', () => renderRootHideList(rootHideSearch.value));

  document.getElementById('btn-root-hide-banks').addEventListener('click', () => {
    const bankPatterns = [
      'sberbank', 'tinkoff', 'tbank', 'vtb', 'alfabank', 'raiffeisen', 'gazprombank',
      'ozon', 'wb.', 'wildberries', 'gosuslugi', 'rostel', 'nalog', 'mirpay',
      'sbp', 'wallet', 'pay', 'bank', 'brawlstars', 'supercell', 'mihoyo', 'roblox'
    ];
    let added = 0;
    for (const app of installedApps) {
      const hay = `${app.pkg} ${app.label}`.toLowerCase();
      if (bankPatterns.some(p => hay.includes(p)) && !rootSelectedSet.has(app.pkg)) {
        rootSelectedSet.add(app.pkg);
        added++;
      }
    }
    renderRootHideList(rootHideSearch.value);
    showToast(added ? `Отмечено ещё ${added} прил.` : 'Подходящие приложения уже отмечены');
  });

  document.getElementById('btn-root-hide-clear').addEventListener('click', () => {
    rootSelectedSet.clear();
    renderRootHideList(rootHideSearch.value);
  });

  btnRootHideApply.addEventListener('click', () => {
    const selectedArr = Array.from(rootSelectedSet);
    const prevArr = Array.from(rootInitialSet);
    if (!hasBridge() || typeof window.AndroidBridge.applyRootIsolation !== 'function') {
      rootHideDialog.close();
      showToast(`Превью: изоляция применится к ${selectedArr.length} приложениям`);
      return;
    }
    btnRootHideApply.disabled = true;
    btnRootHideApply.textContent = 'Применяю…';
    setTimeout(() => {
      try {
        const res = JSON.parse(
          window.AndroidBridge.applyRootIsolation(JSON.stringify(selectedArr), JSON.stringify(prevArr))
        );
        showToast(res.message || (res.ok ? 'Защита применена' : 'Ошибка'));
        if (res.ok) {
          rootHideDialog.close();
          refreshRootIsolationState();
        }
      } catch (_) {
        showToast('Ошибка применения защиты Root');
      } finally {
        btnRootHideApply.disabled = false;
        updateRootApplyButton();
      }
    }, 20);
  });

  if (btnOpenHma) {
    btnOpenHma.addEventListener('click', () => {
      if (hasBridge() && typeof window.AndroidBridge.openAppPackage === 'function' && rootIsolationState.hmaPackage) {
        window.AndroidBridge.openAppPackage(rootIsolationState.hmaPackage);
      } else {
        showToast('Hide My Applist не найден');
      }
    });
  }

  document.getElementById('btn-refresh-stats').addEventListener('click', () => {
    refreshTelemetry();
    showToast('Телеметрия обновлена');
  });

  document.getElementById('btn-export-module').addEventListener('click', () => {
    const fb = document.getElementById('module-feedback');
    if (hasBridge()) {
      const path = window.AndroidBridge.exportMagiskModule();
      fb.textContent = path ? `Сохранено: ${path}` : 'Не удалось сохранить модуль';
      showToast(path ? 'Модуль сохранён в Download' : 'Ошибка экспорта');
    } else {
      fb.textContent = 'На телефоне ZIP сохранится в /sdcard/Download/aura-ios-module.zip';
      showToast('ZIP модуля также лежит в папке magisk-module/ проекта');
    }
  });

  // GitHub Releases OTA Updater
  let pendingApkUrl = '';
  const updateFb = document.getElementById('update-feedback');
  const installBtn = document.getElementById('btn-install-update');

  repoInput.addEventListener('change', () => {
    state.updateRepo = repoInput.value.trim();
    saveState(false);
  });

  function runAuraOtaCheck(silent = false) {
    const repo = repoInput.value.trim() || 'mastermindexperience/aura-os';
    if (!silent) {
      state.updateRepo = repo;
      saveState(false);
      installBtn.hidden = true;
      pendingApkUrl = '';
    }
    if (!repo) {
      if (!silent) updateFb.textContent = 'Введи репозиторий в формате username/repo';
      return;
    }
    if (!hasBridge()) {
      if (!silent) updateFb.textContent = `Превью: на телефоне проверит https://api.github.com/repos/${repo}/releases/latest`;
      return;
    }

    if (!silent) updateFb.textContent = 'Проверяю GitHub Releases…';
    setTimeout(() => {
      try {
        const res = JSON.parse(window.AndroidBridge.checkUpdates(repo));
        if (!res.ok) {
          if (!silent) updateFb.textContent = res.message || 'Ошибка проверки';
          return;
        }
        if (res.hasUpdate) {
          pendingApkUrl = res.apkUrl || '';
          updateFb.textContent = `Доступна AuraOS v${res.latestVersion} (установлена v${res.currentVersion})`;
          installBtn.textContent = `Обновить до v${res.latestVersion}`;
          installBtn.hidden = !pendingApkUrl;
          if (pendingApkUrl) {
            showToast(`Доступна AuraOS v${res.latestVersion} — зайди в «Модуль» для обновления`);
          }
        } else if (!silent) {
          updateFb.textContent = `Установлена актуальная версия v${res.currentVersion}`;
        }
      } catch (_) {
        if (!silent) updateFb.textContent = 'Ошибка разбора ответа GitHub';
      }
    }, 30);
  }

  document.getElementById('btn-check-update').addEventListener('click', () => runAuraOtaCheck(false));

  installBtn.addEventListener('click', () => {
    if (!pendingApkUrl || !hasBridge()) return;
    updateFb.textContent = 'Скачиваю APK и запускаю обновление…';
    setTimeout(() => {
      try {
        const res = JSON.parse(window.AndroidBridge.installUpdate(pendingApkUrl));
        updateFb.textContent = res.message || 'Готово';
        showToast(res.message || 'Обновление');
      } catch (_) {
        updateFb.textContent = 'Ошибка установки обновления';
      }
    }, 30);
  });

  // Pause clock timer when page is hidden (battery hygiene)
  let clockTimer = null;
  function startTicker() {
    if (clockTimer) return;
    updateClockDigits();
    clockTimer = setInterval(updateClockDigits, 1000);
  }
  function stopTicker() {
    if (clockTimer) {
      clearInterval(clockTimer);
      clockTimer = null;
    }
  }
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') startTicker();
    else stopTicker();
  });

  // AI Mentor / Phone-to-AI Dialog
  const aiDialog = document.getElementById('ai-dialog');
  const aiKeyInput = document.getElementById('ai-api-key');
  const aiPromptInput = document.getElementById('ai-prompt-input');
  const aiRespBox = document.getElementById('ai-response-box');
  aiKeyInput.value = localStorage.getItem('aura_gemini_key') || '';

  window.openAuraAiDialog = function () {
    if (aiDialog && !aiDialog.open) aiDialog.showModal();
  };

  document.getElementById('btn-open-ai-mentor').addEventListener('click', window.openAuraAiDialog);

  document.getElementById('btn-ai-send').addEventListener('click', () => {
    const key = aiKeyInput.value.trim();
    localStorage.setItem('aura_gemini_key', key);
    const prompt = aiPromptInput.value.trim();
    if (!prompt) {
      aiRespBox.textContent = 'Напиши вопрос в поле выше.';
      return;
    }
    if (!hasBridge() || typeof window.AndroidBridge.askAiMentor !== 'function') {
      aiRespBox.textContent = 'На телефоне отправит запрос напрямую в Gemini 2.5 Flash.';
      return;
    }
    aiRespBox.textContent = 'Думаю…';
    setTimeout(() => {
      try {
        const res = JSON.parse(window.AndroidBridge.askAiMentor(key, prompt));
        aiRespBox.textContent = res.ok ? res.text : (res.message || 'Ошибка ответа');
      } catch (_) {
        aiRespBox.textContent = 'Ошибка обращения к ИИ';
      }
    }, 30);
  });

  document.getElementById('btn-ai-web').addEventListener('click', () => {
    if (hasBridge() && typeof window.AndroidBridge.openExternalUrl === 'function') {
      window.AndroidBridge.openExternalUrl('https://gemini.google.com');
    } else {
      window.open('https://gemini.google.com', '_blank');
    }
  });

  document.getElementById('btn-ai-rdp').addEventListener('click', () => {
    if (hasBridge() && typeof window.AndroidBridge.openExternalUrl === 'function') {
      window.AndroidBridge.openExternalUrl('https://remotedesktop.google.com/access');
    } else {
      window.open('https://remotedesktop.google.com/access', '_blank');
    }
  });

  // Tendies (.tendies iOS PosterBoard Live Wallpaper)
  const tendiesGroup = document.getElementById('tendies-packs-group');
  function renderTendiesPacks() {
    if (!tendiesGroup) return;
    let packs = [{ id: 'minecraft', name: 'Minecraft 3D (iOS Poster)', active: true }];
    if (hasBridge() && typeof window.AndroidBridge.getTendiesPacks === 'function') {
      try {
        packs = JSON.parse(window.AndroidBridge.getTendiesPacks()) || packs;
      } catch (_) {}
    }
    tendiesGroup.innerHTML = '';
    for (const p of packs) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'pill-opt' + (p.active ? ' is-active' : '');
      btn.dataset.tendiesId = p.id;
      btn.textContent = p.name;
      tendiesGroup.appendChild(btn);
    }
  }

  if (tendiesGroup) {
    tendiesGroup.addEventListener('click', e => {
      const btn = e.target.closest('[data-tendies-id]');
      if (!btn) return;
      const id = btn.dataset.tendiesId;
      if (hasBridge() && typeof window.AndroidBridge.selectTendiesPack === 'function') {
        window.AndroidBridge.selectTendiesPack(id);
      }
      renderTendiesPacks();
      showToast('Выбран пак: ' + btn.textContent);
    });
  }

  const btnApplyTendies = document.getElementById('btn-apply-tendies');
  if (btnApplyTendies) {
    btnApplyTendies.addEventListener('click', () => {
      if (hasBridge() && typeof window.AndroidBridge.applyTendiesWallpaper === 'function') {
        window.AndroidBridge.applyTendiesWallpaper();
      } else {
        showToast('Откроет системную установку живых обоев AuraOS (.tendies)');
      }
    });
  }

  const btnImportTendies = document.getElementById('btn-import-tendies');
  if (btnImportTendies) {
    btnImportTendies.addEventListener('click', () => {
      if (hasBridge() && typeof window.AndroidBridge.importTendiesFile === 'function') {
        window.AndroidBridge.importTendiesFile();
      } else {
        showToast('На телефоне откроет выбор файла .tendies');
      }
    });
  }

  window.onTendiesUpdated = function (ok) {
    renderTendiesPacks();
    showToast(ok ? 'Пак .tendies импортирован! Нажми «Установить живые обои»' : 'Не удалось прочитать файл .tendies');
  };

  loadInitialState();
  syncControlsFromState();
  renderTendiesPacks();
  refreshRootIsolationState();
  startTicker();
  if (hasBridge() && typeof window.AndroidBridge.consumeInitialTab === 'function') {
    if (window.AndroidBridge.consumeInitialTab() === 'ai') {
      window.openAuraAiDialog();
    }
  }
  setTimeout(() => runAuraOtaCheck(true), 1200);
})();

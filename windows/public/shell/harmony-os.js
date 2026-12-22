/* =====================================================================
   Parseh v4.1.1 — HarmonyOS NEXT Controls for Windows Desktop
   - Top-edge pull-down / drag -> Super Control Center & Settings Shade
   - Bottom-edge swipe-up -> Full App Drawer with spring-zoom icons
   - Optional 4-digit PIN Lock screen (salted SHA-256 via Web Crypto)
   ===================================================================== */
(function () {
  'use strict';

  var LOCK_KEY = 'parseh_hm_pin_hash_v1';
  var SALT = 'parseh_harmony_lock_salt_v411:';
  var unlocked = false;

  async function sha256(txt) {
    var buf = new TextEncoder().encode(SALT + txt);
    var dig = await crypto.subtle.digest('SHA-256', buf);
    return Array.from(new Uint8Array(dig)).map(function (b) { return b.toString(16).padStart(2, '0'); }).join('');
  }

  function hasLock() {
    try { return !!localStorage.getItem(LOCK_KEY); } catch (e) { return false; }
  }

  function closeOverlays() {
    document.querySelectorAll('.hm-shade-backdrop').forEach(function (el) { el.remove(); });
  }

  function openControlCenter() {
    closeOverlays();
    var bd = document.createElement('div');
    bd.className = 'hm-shade-backdrop';
    bd.onclick = function (e) { if (e.target === bd) bd.remove(); };
    var lockOn = hasLock();
    bd.innerHTML =
      '<div class="hm-panel">' +
        '<div style="display:flex;justify-content:space-between;align-items:center;">' +
          '<div><h3 style="margin:0;font-size:19px;font-weight:800;">کنترل‌سنتر پرسه OS 4.1.1</h3>' +
          '<div style="font-size:11px;opacity:.85;">مدیریت سریع، قفل برنامه، آب‌وهوا و تنظیمات</div></div>' +
          '<button type="button" class="sv-btn-soft" data-hm-close="1">بستن</button>' +
        '</div>' +
        '<div class="hm-pill-grid">' +
          '<button type="button" class="hm-tile is-blue" data-hm-open="v2ray"><b>V2Ray / Xray</b><small>ضد-فریز مخابرات فعال</small></button>' +
          '<button type="button" class="hm-tile is-orange" data-hm-open="quick"><b>اتصال سریع</b><small>اسکن و انتخاب خودکار</small></button>' +
          '<button type="button" class="hm-tile ' + (lockOn ? 'is-blue' : '') + '" data-hm-lock="1"><b>قفل برنامه</b><small>' + (lockOn ? 'فعال (تغییر/حذف)' : 'تنظیم رمز ۴ رقمی') + '</small></button>' +
          '<button type="button" class="hm-tile" data-hm-drawer="1"><b>همه ابزارها</b><small>صفحه اصلی / کشو</small></button>' +
          '<button type="button" class="hm-tile" data-hm-region="1"><b>آب‌وهوا و اخبار</b><small>به‌روزرسانی موقعیت VPN</small></button>' +
          '<button type="button" class="hm-tile" data-hm-open="settings"><b>تنظیمات</b><small>ظاهر، شبکه و DNS</small></button>' +
        '</div>' +
      '</div>';
    bd.querySelector('[data-hm-close]').onclick = function () { bd.remove(); };
    bd.querySelectorAll('[data-hm-open]').forEach(function (b) {
      b.onclick = function () {
        bd.remove();
        if (window.MV && MV.wm) MV.wm.open(b.dataset.hmOpen);
      };
    });
    bd.querySelector('[data-hm-drawer]').onclick = function () { bd.remove(); openAppDrawer(); };
    bd.querySelector('[data-hm-region]').onclick = function () {
      if (window.MV && MV.widgets && MV.widgets.refreshRegion) MV.widgets.refreshRegion();
      if (typeof window.toast === 'function') window.toast('در حال به‌روزرسانی آب‌وهوا و اخبار منطقه VPN...');
      bd.remove();
    };
    bd.querySelector('[data-hm-lock]').onclick = function () {
      bd.remove();
      openLockSetup();
    };
    document.body.appendChild(bd);
  }

  function openAppDrawer() {
    closeOverlays();
    var apps = (window.MV && MV.apps && MV.apps.all) ? MV.apps.all() : [];
    var bd = document.createElement('div');
    bd.className = 'hm-shade-backdrop is-bottom';
    bd.onclick = function (e) { if (e.target === bd) bd.remove(); };
    var cards = apps.map(function (a) {
      return '<button type="button" class="hm-drawer-item" data-id="' + MV.esc(a.id) + '">' +
        MV.apps.iconHTML(a, 46) +
        '<span>' + MV.esc(MV.apps.label(a)) + '</span></button>';
    }).join('');
    bd.innerHTML =
      '<div class="hm-panel" style="width:min(760px,100%);">' +
        '<div style="display:flex;justify-content:space-between;align-items:center;">' +
          '<div><h3 style="margin:0;font-size:19px;font-weight:800;">صفحهٔ اصلی و کشوی ابزارها</h3>' +
          '<div style="font-size:11px;opacity:.85;">' + apps.length + ' ابزار پرسه</div></div>' +
          '<button type="button" class="sv-btn-soft" data-hm-close="1">بستن</button>' +
        '</div>' +
        '<div class="hm-drawer-grid">' + cards + '</div>' +
      '</div>';
    bd.querySelector('[data-hm-close]').onclick = function () { bd.remove(); };
    bd.querySelectorAll('[data-id]').forEach(function (b) {
      b.onclick = function () {
        bd.remove();
        if (window.MV && MV.wm) MV.wm.open(b.dataset.id);
      };
    });
    document.body.appendChild(bd);
  }

  function showLockScreen(setupMode) {
    var existing = document.querySelector('.hm-lock-overlay');
    if (existing) existing.remove();
    var el = document.createElement('div');
    el.className = 'hm-lock-overlay';
    var pin = '';
    var first = null;
    el.innerHTML =
      '<div style="text-align:center;">' +
        '<div id="hm-lock-clock" style="font-size:52px;font-weight:800;line-height:1;">' + new Date().toLocaleTimeString('fa-IR', { hour: '2-digit', minute: '2-digit' }) + '</div>' +
        '<div id="hm-lock-msg" style="margin-top:10px;font-size:14px;font-weight:700;">' + (setupMode ? 'رمز عددی ۴ رقمی جدید را وارد کنید' : 'برای باز کردن پرسه رمز ۴ رقمی را بزنید') + '</div>' +
        '<div id="hm-lock-dots" style="margin-top:14px;letter-spacing:10px;font-size:20px;">○ ○ ○ ○</div>' +
      '</div>' +
      '<div class="hm-pin-grid">' +
        ['1','2','3','4','5','6','7','8','9','','0','⌫'].map(function (k) {
          return k ? '<button type="button" class="hm-pin-btn" data-k="' + k + '">' + k + '</button>' : '<span></span>';
        }).join('') +
      '</div>' +
      (setupMode ? '<button type="button" class="sv-btn-soft" id="hm-lock-cancel">انصراف</button>' : '');
    function drawDots() {
      var d = el.querySelector('#hm-lock-dots');
      if (d) d.textContent = [0,1,2,3].map(function (i) { return i < pin.length ? '●' : '○'; }).join(' ');
    }
    var cancel = el.querySelector('#hm-lock-cancel');
    if (cancel) cancel.onclick = function () { el.remove(); };
    el.querySelectorAll('[data-k]').forEach(function (btn) {
      btn.onclick = async function () {
        var k = btn.dataset.k;
        var msg = el.querySelector('#hm-lock-msg');
        if (k === '⌫') { pin = pin.slice(0, -1); drawDots(); return; }
        if (pin.length >= 4) return;
        pin += k;
        drawDots();
        if (pin.length === 4) {
          if (setupMode) {
            if (!first) { first = pin; pin = ''; drawDots(); msg.textContent = 'رمز را دوباره برای تأیید وارد کنید'; }
            else if (first === pin) {
              localStorage.setItem(LOCK_KEY, await sha256(pin));
              if (typeof window.toast === 'function') window.toast('قفل برنامه پرسه فعال شد');
              el.remove();
            } else {
              first = null; pin = ''; drawDots(); msg.textContent = 'رمزها یکسان نبودند؛ دوباره تلاش کنید';
            }
          } else {
            var h = await sha256(pin);
            if (h === localStorage.getItem(LOCK_KEY)) { unlocked = true; el.remove(); }
            else { pin = ''; drawDots(); msg.textContent = 'رمز اشتباه است'; }
          }
        }
      };
    });
    document.body.appendChild(el);
  }

  function openLockSetup() {
    if (!hasLock()) { showLockScreen(true); return; }
    var bd = document.createElement('div');
    bd.className = 'hm-shade-backdrop';
    bd.onclick = function (e) { if (e.target === bd) bd.remove(); };
    bd.innerHTML =
      '<div class="hm-panel" style="width:min(380px,100%);text-align:center;">' +
        '<h3 style="margin:0 0 8px;">قفل امنیتی فعال است</h3>' +
        '<div style="display:flex;gap:8px;justify-content:center;margin-top:14px;">' +
          '<button type="button" class="sv-btn-warm" data-chg="1">تغییر رمز</button>' +
          '<button type="button" class="sv-btn-soft" data-off="1">غیرفعال‌سازی</button>' +
        '</div>' +
      '</div>';
    bd.querySelector('[data-chg]').onclick = function () { bd.remove(); showLockScreen(true); };
    bd.querySelector('[data-off]').onclick = function () {
      localStorage.removeItem(LOCK_KEY);
      if (typeof window.toast === 'function') window.toast('قفل برنامه غیرفعال شد');
      bd.remove();
    };
    document.body.appendChild(bd);
  }

  function init() {
    // Pull-down handle under the top bar
    var handle = document.createElement('div');
    handle.className = 'hm-pull-hint';
    handle.title = 'بکشید پایین یا کلیک کنید: کنترل‌سنتر پرسه OS';
    var dragStartY = null;
    handle.addEventListener('pointerdown', function (e) { dragStartY = e.clientY; });
    window.addEventListener('pointerup', function (e) {
      if (dragStartY !== null && e.clientY - dragStartY > 36) openControlCenter();
      dragStartY = null;
    });
    handle.addEventListener('click', openControlCenter);
    document.body.appendChild(handle);

    // Wheel/key shortcut: Alt+C control center, Alt+A app drawer
    window.addEventListener('keydown', function (e) {
      if (e.altKey && e.key.toLowerCase() === 'c') openControlCenter();
      if (e.altKey && e.key.toLowerCase() === 'a') openAppDrawer();
    });

    if (hasLock() && !unlocked) showLockScreen(false);
  }

  window.ParsehHarmonyOS = { openControlCenter: openControlCenter, openAppDrawer: openAppDrawer, openLockSetup: openLockSetup };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();

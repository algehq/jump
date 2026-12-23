(function () {
  var U = window.JumpUserScripts;
  if (!U) return;
  var $ = function (id) { return document.getElementById(id); };
  var listView = $('listView');
  var editorView = $('editorView');
  var listContent = $('listContent');
  var countLabel = $('countLabel');
  var code = $('code');
  var lineNumbers = $('lineNumbers');
  var metaBar = $('metaBar');
  var statsLabel = $('statsLabel');
  var editorTitle = $('editorTitle');
  var editorSub = $('editorSub');
  var deleteBtn = $('deleteBtn');
  var modal = $('modal');
  var modalTitle = $('modalTitle');
  var modalBody = $('modalBody');
  var modalActions = $('modalActions');

  var scripts = [];
  var current = null;
  var isNew = false;
  var editorHistoryPushed = false;

  var CODE_ICON = '<svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M8 8l-4 4 4 4M16 8l4 4-4 4M13.5 5l-3 14"/></svg>';

  var HELP_HTML = [
    '<p>Scripts are Tampermonkey-style userscripts. The metadata block at the top tells Jump where and how to run the script; the rest of the file is ordinary JavaScript.</p>',
    '<h3>Metadata block</h3>',
    '<pre>// ==UserScript==\n// @name         My script\n// @namespace    https://jump.local/\n// @version      0.1\n// @description  What the script does\n// @author       You\n// @match        *://*.example.com/*\n// @run-at       document-end\n// @grant        none\n// ==/UserScript==</pre>',
    '<h3>Metadata keys</h3>',
    '<ul>',
    '<li><b>@name</b> — display name of the userscript.</li>',
    '<li><b>@namespace</b> — together with @name identifies the script.</li>',
    '<li><b>@version</b> — version shown in the list.</li>',
    '<li><b>@description</b> — short summary shown in the list.</li>',
    '<li><b>@author</b> — author name.</li>',
    '<li><b>@match / @include</b> — URL rules where the script runs. @match uses scheme://host/path with * wildcards. @include also accepts glob patterns and /regex/ rules.</li>',
    '<li><b>@exclude-match / @exclude</b> — URL rules where the script must not run.</li>',
    '<li><b>@run-at</b> — document-end, document-idle or document-start. Scripts are injected after page load in this version.</li>',
    '<li><b>@grant</b> — GM_* APIs requested by the script (informational).</li>',
    '<li><b>@noframes</b> — run only in the top-level page.</li>',
    '<li><b>@require, @resource, @icon, @license, @homepageURL, @supportURL, @downloadURL, @updateURL</b> — parsed and available in GM_info.script.</li>',
    '</ul>',
    '<h3>Matching examples</h3>',
    '<pre>// @match        *://*/*\n// @match        https://example.com/*\n// @match        *://*.example.com/path/*\n// @exclude-match *://*.example.com/private/*\n// @include      https://example.org/*\n// @exclude      /^https?:\\/\\/example\\.org\\/admin/</pre>',
    '<p>Use <code>&lt;all_urls&gt;</code> or <code>*</code> to match every http and https page. At least one @match or @include rule is required.</p>',
    '<h3>Supported GM_* APIs</h3>',
    '<p>Available when a script uses them: <code>GM_getValue</code>, <code>GM_setValue</code>, <code>GM_deleteValue</code>, <code>GM_listValues</code>, <code>GM_addStyle</code>, <code>GM_addElement</code>, <code>GM_setClipboard</code>, <code>GM_xmlhttpRequest</code>, <code>GM_download</code> and <code>GM_info</code>. <code>unsafeWindow</code> is the page window.</p>',
    '<h3>Notes</h3>',
    '<ul>',
    '<li>Scripts run only on http and https pages; internal jump:// pages are never modified.</li>',
    '<li>Use the switch in the list to enable or disable a script without editing it.</li>',
    '<li>Metadata is parsed on save. If a script has no metadata block, Jump offers to add the default block.</li>',
    '<li>Stored values, styles and network requests are isolated to this add-on by Jump\'s add-on permission system.</li>',
    '</ul>'
  ].join('\n');

  function applyTheme() {
    var info = {};
    try { info = jumpAddon.app.info(); } catch (e) {}
    var root = document.documentElement.style;
    var map = {
      bg: '--bg', chrome: '--chrome', panel: '--panel', card: '--card', text: '--text', icon: '--icon',
      hint: '--hint', subText: '--sub', divider: '--divider', border: '--border', accent: '--accent',
      fieldBg: '--field', red: '--red'
    };
    for (var key in map) {
      if (Object.prototype.hasOwnProperty.call(map, key) && info[key]) root.setProperty(map[key], info[key]);
    }
    if (info.night) document.body.classList.add('night');
  }

  function loadScripts() {
    try {
      var arr = jumpAddon.storage.getJSON('scripts', []);
      return Array.isArray(arr) ? arr : [];
    } catch (e) {
      return [];
    }
  }

  function saveScripts() {
    try {
      jumpAddon.storage.setJSON('scripts', scripts);
    } catch (e) {
      try { jumpAddon.ui.toast('Unable to save scripts'); } catch (_) {}
    }
  }

  function toast(msg) {
    try { jumpAddon.ui.toast(msg); } catch (e) {}
  }

  function genId() {
    return 's' + Date.now().toString(36) + Math.random().toString(36).slice(2, 7);
  }

  function metaOf(script) {
    if (!script || typeof script.code !== 'string') return null;
    return U.parseMeta(script.code);
  }

  function displayName(script) {
    var meta = metaOf(script);
    return (meta && meta.name) || script.name || 'Untitled script';
  }

  function renderList() {
    countLabel.textContent = scripts.length + (scripts.length === 1 ? ' script' : ' scripts');
    listContent.innerHTML = '';
    if (!scripts.length) {
      var empty = document.createElement('div');
      empty.className = 'empty';
      var face = document.createElement('div');
      face.className = 'face';
      face.textContent = '¯\\_(ツ)_/¯';
      empty.appendChild(face);
      var title = document.createElement('div');
      title.className = 'empty-title';
      title.textContent = 'Empty';
      empty.appendChild(title);
      var sub = document.createElement('div');
      sub.className = 'empty-sub';
      sub.textContent = 'Create a Tampermonkey-style userscript to modify pages that match its @match rules.';
      empty.appendChild(sub);
      var btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'text-btn accent';
      btn.textContent = 'NEW SCRIPT';
      btn.addEventListener('click', openNew);
      empty.appendChild(btn);
      listContent.appendChild(empty);
      return;
    }
    for (var i = 0; i < scripts.length; i++) {
      var s = scripts[i];
      if (!s) continue;
      var meta = metaOf(s);
      var name = (meta && meta.name) || s.name || 'Untitled script';
      var desc = (meta && meta.description) || s.description || '';
      var version = (meta && meta.version) || s.version || '';
      var row = document.createElement('div');
      row.className = 'script-row';
      row.setAttribute('role', 'button');
      row.setAttribute('tabindex', '0');
      var icon = document.createElement('div');
      icon.className = 'row-icon';
      icon.innerHTML = CODE_ICON;
      row.appendChild(icon);
      var main = document.createElement('div');
      main.className = 'row-main';
      var nameEl = document.createElement('div');
      nameEl.className = 'row-name';
      nameEl.textContent = name;
      main.appendChild(nameEl);
      var metaEl = document.createElement('div');
      metaEl.className = 'row-meta';
      var metaText = meta ? ((desc ? desc + ' • ' : '') + 'v' + (version || '0.1')) : 'No metadata block';
      metaEl.textContent = metaText;
      main.appendChild(metaEl);
      row.appendChild(main);

      var sw = document.createElement('label');
      sw.className = 'switch';
      sw.setAttribute('title', 'Enable or disable script');
      var input = document.createElement('input');
      input.type = 'checkbox';
      input.checked = s.enabled !== false;
      input.setAttribute('aria-label', 'Enable ' + name);
      input.addEventListener('change', function (script, box) {
        return function () {
          script.enabled = box.checked;
          saveScripts();
        };
      }(s, input));
      input.addEventListener('click', function (e) { e.stopPropagation(); });
      var track = document.createElement('span');
      track.className = 'track';
      var thumb = document.createElement('span');
      thumb.className = 'thumb';
      sw.appendChild(input);
      sw.appendChild(track);
      sw.appendChild(thumb);
      sw.addEventListener('click', function (e) { e.stopPropagation(); });
      row.appendChild(sw);

      row.addEventListener('click', function (script) {
        return function () { openExisting(script); };
      }(s));
      row.addEventListener('keydown', function (script, e) {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          openExisting(script);
        }
      }.bind(null, s));
      listContent.appendChild(row);
    }
  }

  function openNew() {
    current = {
      id: genId(),
      name: 'New Userscript',
      namespace: 'https://jump.local/',
      description: 'try to take over the world!',
      version: '0.1',
      matches: '*://*/*',
      excludes: '',
      runAt: 'document-end',
      code: U.DEFAULT_TEMPLATE,
      enabled: true,
      created: Date.now(),
      updated: Date.now()
    };
    isNew = true;
    openEditor();
  }

  function openExisting(script) {
    current = script;
    isNew = false;
    openEditor();
  }

  function openEditor() {
    code.value = current && typeof current.code === 'string' ? current.code : U.DEFAULT_TEMPLATE;
    deleteBtn.classList.toggle('hidden', isNew);
    listView.classList.add('hidden');
    editorView.classList.remove('hidden');
    if (!editorHistoryPushed) {
      editorHistoryPushed = true;
      try { history.pushState({ editor: true }, ''); } catch (e) {}
    }
    code.scrollTop = 0;
    code.scrollLeft = 0;
    updateEditorUi();
    setTimeout(function () { try { code.focus(); } catch (e) {} }, 60);
  }

  function showListDirect() {
    editorView.classList.add('hidden');
    listView.classList.remove('hidden');
    current = null;
    isNew = false;
    renderList();
  }

  function exitEditor() {
    if (editorHistoryPushed) {
      editorHistoryPushed = false;
      try {
        history.back();
        return;
      } catch (e) {}
    }
    showListDirect();
  }

  window.addEventListener('popstate', function () {
    if (editorHistoryPushed) editorHistoryPushed = false;
    if (!modal.classList.contains('hidden')) closeModal();
    if (!editorView.classList.contains('hidden')) showListDirect();
  });

  function updateEditorUi() {
    var text = code.value;
    var lines = text.split('\n').length;
    var nums = [];
    for (var i = 1; i <= lines; i++) nums.push(i);
    lineNumbers.textContent = nums.join('\n');
    lineNumbers.scrollTop = code.scrollTop;

    var meta = U.parseMeta(text);
    metaBar.innerHTML = '';
    metaBar.className = 'editor-meta';
    if (!meta) {
      metaBar.classList.add('warn');
      var warn = document.createElement('span');
      warn.textContent = 'No metadata block yet. Add // ==UserScript== ... // ==/UserScript== before saving.';
      metaBar.appendChild(warn);
      var add = document.createElement('button');
      add.type = 'button';
      add.className = 'inline-btn';
      add.textContent = 'ADD METADATA';
      add.addEventListener('click', addMetadataBlock);
      metaBar.appendChild(add);
    } else {
      var matches = meta.matches.concat(meta.includes);
      var name = meta.name || 'Unnamed script';
      var version = meta.version || '0.1';
      var summary = name + ' • v' + version + ' • ' + matches.length + ' match rule' + (matches.length === 1 ? '' : 's');
      if (!matches.length) {
        metaBar.classList.add('warn');
        summary = name + ' • v' + version + ' • no @match or @include rule';
      }
      var info = document.createElement('span');
      info.textContent = summary;
      metaBar.appendChild(info);
    }

    editorTitle.textContent = meta && meta.name ? meta.name : (isNew ? 'New script' : (current && current.name ? current.name : 'Script'));
    editorSub.textContent = meta && meta.version ? 'v' + meta.version : (isNew ? 'Tampermonkey-style userscript' : '');
    statsLabel.textContent = lines + (lines === 1 ? ' line' : ' lines') + ' · ' + text.length + ' chars';
  }

  function addMetadataBlock() {
    if (!code.value.trim()) code.value = U.DEFAULT_TEMPLATE;
    else code.value = U.DEFAULT_METADATA + code.value;
    updateEditorUi();
    try { code.focus(); } catch (e) {}
  }

  function insertText(text) {
    var start = code.selectionStart;
    var end = code.selectionEnd;
    if (typeof code.setRangeText === 'function') {
      code.setRangeText(text, start, end, 'end');
    } else {
      code.value = code.value.substring(0, start) + text + code.value.substring(end);
      code.selectionStart = code.selectionEnd = start + text.length;
    }
    updateEditorUi();
  }

  code.addEventListener('input', updateEditorUi);
  code.addEventListener('scroll', function () {
    lineNumbers.scrollTop = code.scrollTop;
  });
  code.addEventListener('keydown', function (e) {
    if (e.key === 'Tab' && !e.ctrlKey && !e.metaKey && !e.altKey) {
      e.preventDefault();
      insertText('  ');
      return;
    }
    if (e.key === 'Enter' && !e.shiftKey && !e.ctrlKey && !e.metaKey && !e.altKey) {
      var start = code.selectionStart;
      var end = code.selectionEnd;
      if (start !== end) return;
      var before = code.value.substring(0, start);
      var lineStart = before.lastIndexOf('\n') + 1;
      var line = before.substring(lineStart);
      var indent = /^[ \t]*/.exec(line)[0];
      var trimmed = before.replace(/[ \t]+$/, '');
      var prev = trimmed.slice(-1);
      if (prev === '{' || prev === '[' || prev === '(') indent += '  ';
      e.preventDefault();
      insertText('\n' + indent);
    }
  });

  function saveCurrent() {
    if (!current) return;
    var text = code.value;
    var meta = U.parseMeta(text);
    if (!meta) {
      showModal({
        title: 'Script invalid',
        message: 'This script has no metadata block so it cannot be saved. Do you want to add a default metadata block to it?',
        buttons: [
          { label: 'Cancel' },
          { label: 'Add metadata block', primary: true, action: function () {
            addMetadataBlock();
            closeModal();
            saveCurrent();
          } }
        ]
      });
      return;
    }
    var matches = meta.matches.concat(meta.includes);
    if (!matches.length) {
      showModal({
        title: 'Missing match rule',
        message: 'Add at least one @match or @include line to the metadata block so the script knows where to run.',
        buttons: [{ label: 'OK', primary: true }]
      });
      return;
    }
    var s = current;
    s.id = s.id || genId();
    s.name = meta.name || 'New Userscript';
    s.namespace = meta.namespace || '';
    s.description = meta.description || '';
    s.version = meta.version || '0.1';
    s.matches = matches.join('\n');
    s.excludes = meta.excludes.concat(meta.excludesMatch).join('\n');
    s.runAt = meta.runAt || 'document-end';
    s.code = text;
    if (typeof s.enabled !== 'boolean') s.enabled = true;
    s.created = s.created || Date.now();
    s.updated = Date.now();
    var idx = -1;
    for (var i = 0; i < scripts.length; i++) {
      if (scripts[i] && scripts[i].id === s.id) {
        idx = i;
        break;
      }
    }
    if (idx >= 0) scripts[idx] = s;
    else scripts.unshift(s);
    saveScripts();
    toast('Script saved');
    exitEditor();
  }

  function deleteCurrent() {
    if (!current || isNew) return;
    var name = displayName(current);
    showModal({
      title: 'Delete script',
      message: 'Delete "' + name + '"? This cannot be undone.',
      buttons: [
        { label: 'Cancel' },
        { label: 'Delete', danger: true, action: function () {
          var id = current.id;
          var next = [];
          for (var i = 0; i < scripts.length; i++) {
            if (scripts[i] && scripts[i].id !== id) next.push(scripts[i]);
          }
          scripts = next;
          saveScripts();
          closeModal();
          toast('Script deleted');
          exitEditor();
        } }
      ]
    });
  }

  function showHelp() {
    showModal({
      title: 'Userscript help',
      html: HELP_HTML,
      buttons: [{ label: 'Close', primary: true }]
    });
  }

  function showModal(opts) {
    modalTitle.textContent = opts.title || '';
    modalBody.innerHTML = '';
    if (opts.html) {
      modalBody.innerHTML = opts.html;
    } else {
      var p = document.createElement('p');
      p.textContent = opts.message || '';
      modalBody.appendChild(p);
    }
    modalActions.innerHTML = '';
    var buttons = opts.buttons && opts.buttons.length ? opts.buttons : [{ label: 'OK', primary: true }];
    for (var i = 0; i < buttons.length; i++) {
      (function (b) {
        var btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'text-btn' + (b.primary ? ' accent' : '') + (b.danger ? ' danger' : '');
        btn.textContent = b.label;
        btn.addEventListener('click', function () {
          if (b.action) b.action();
          else closeModal();
        });
        modalActions.appendChild(btn);
      })(buttons[i]);
    }
    modal.classList.remove('hidden');
  }

  function closeModal() {
    modal.classList.add('hidden');
  }

  $('newBtn').addEventListener('click', openNew);
  $('editorBack').addEventListener('click', exitEditor);
  $('helpBtn').addEventListener('click', showHelp);
  $('saveBtn').addEventListener('click', saveCurrent);
  $('deleteBtn').addEventListener('click', deleteCurrent);
  $('modalClose').addEventListener('click', closeModal);
  $('modalBackdrop').addEventListener('click', closeModal);
  document.addEventListener('keydown', function (e) {
    if (e.key === 'Escape' && !modal.classList.contains('hidden')) closeModal();
  });

  try {
    if (history.state && history.state.editor) history.replaceState(null, '');
  } catch (e) {}
  applyTheme();
  scripts = loadScripts();
  renderList();
})();

(function () {
  var U = window.JumpUserScripts;
  if (!U || typeof jumpAddon === 'undefined') return;
  var scripts = [];
  try {
    scripts = jumpAddon.storage.getJSON('scripts', []);
  } catch (e) {
    return;
  }
  if (!Array.isArray(scripts) || !scripts.length) return;
  var url = location.href;
  for (var i = 0; i < scripts.length; i++) {
    var s = scripts[i];
    if (!s || s.enabled === false || typeof s.code !== 'string') continue;
    var meta = U.parseMeta(s.code);
    if (!meta || !U.scriptMatches(meta, url)) continue;
    try {
      runScript(s, meta);
    } catch (e) {
      try {
        console.error('[Userscript] ' + (meta.name || s.name || 'script'), e);
      } catch (_) {
      }
    }
  }

  function runScript(s, meta) {
    var id = String(s.id || meta.name || 'script');
    var prefix = 'gm:' + id + ':';
    function storeKey(key) {
      return prefix + String(key);
    }
    function gmGet(key, def) {
      try {
        var raw = jumpAddon.storage.get(storeKey(key), null);
        if (raw === null) return def;
        return JSON.parse(raw);
      } catch (e) {
        return def;
      }
    }
    function gmSet(key, value) {
      try {
        jumpAddon.storage.set(storeKey(key), JSON.stringify(value));
      } catch (e) {
      }
    }
    var gm = {
      GM_info: {
        scriptHandler: 'Jump Userscripts',
        version: '1.0.0',
        script: {
          name: meta.name || '',
          namespace: meta.namespace || '',
          version: meta.version || '',
          description: meta.description || '',
          author: meta.author || '',
          matches: meta.matches.slice(),
          includes: meta.includes.slice(),
          excludes: meta.excludes.slice(),
          excludesMatch: meta.excludesMatch.slice(),
          runAt: meta.runAt || 'document-end',
          grant: meta.grants.slice()
        }
      },
      unsafeWindow: window,
      GM_getValue: gmGet,
      GM_setValue: gmSet,
      GM_deleteValue: function (key) {
        try {
          jumpAddon.storage.remove(storeKey(key));
        } catch (e) {
        }
      },
      GM_listValues: function () {
        try {
          return jumpAddon.storage.keys()
            .filter(function (k) { return k.indexOf(prefix) === 0; })
            .map(function (k) { return k.substring(prefix.length); });
        } catch (e) {
          return [];
        }
      },
      GM_addStyle: function (css) {
        var style = document.createElement('style');
        style.textContent = String(css);
        (document.head || document.documentElement).appendChild(style);
        return style;
      },
      GM_addElement: function (tag, attrs) {
        var el = document.createElement(String(tag));
        if (attrs && typeof attrs === 'object') {
          for (var k in attrs) {
            if (Object.prototype.hasOwnProperty.call(attrs, k)) {
              if (k === 'textContent') el.textContent = String(attrs[k]);
              else el.setAttribute(k, String(attrs[k]));
            }
          }
        }
        (document.head || document.body || document.documentElement).appendChild(el);
        return el;
      },
      GM_setClipboard: function (text) {
        try {
          jumpAddon.clipboard.write(String(text));
        } catch (e) {
        }
      },
      GM_download: function (url, name) {
        try {
          var a = document.createElement('a');
          a.href = String(url);
          if (name) a.download = String(name);
          a.style.display = 'none';
          (document.body || document.documentElement).appendChild(a);
          a.click();
          setTimeout(function () {
            try { a.remove(); } catch (e) {}
          }, 100);
        } catch (e) {
        }
      },
      GM_xmlhttpRequest: function (details) {
        details = details || {};
        var aborted = false;
        setTimeout(function () {
          if (aborted) return;
          try {
            var res = jumpAddon.http.request({
              url: String(details.url || ''),
              method: details.method || 'GET',
              headers: details.headers || {},
              body: details.data === undefined ? null : String(details.data)
            });
            var resp = {
              status: res.status,
              statusText: '',
              responseText: res.body,
              response: res.body,
              finalUrl: res.url || details.url,
              readyState: 4
            };
            if (typeof details.onreadystatechange === 'function') details.onreadystatechange(resp);
            if (typeof details.onload === 'function') details.onload(resp);
          } catch (e) {
            if (typeof details.onerror === 'function') {
              details.onerror({ error: String(e && e.message ? e.message : e) });
            }
          }
        }, 0);
        return {
          abort: function () {
            aborted = true;
          }
        };
      }
    };
    var names = Object.keys(gm);
    var args = names.map(function (k) { return gm[k]; });
    var fn = Function.apply(null, names.concat([s.code]));
    fn.apply(window, args);
  }
})();

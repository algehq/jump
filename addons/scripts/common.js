(function () {
  if (window.JumpUserScripts) return;
  var META_START = '// ==UserScript==';
  var META_END = '// ==/UserScript==';
  var DEFAULT_TEMPLATE = "// ==UserScript==\n"
    + "// @name         New Userscript\n"
    + "// @namespace    https://jump.local/\n"
    + "// @version      0.1\n"
    + "// @description  try to take over the world!\n"
    + "// @author       You\n"
    + "// @match        *://*/*\n"
    + "// @run-at       document-end\n"
    + "// @grant        none\n"
    + "// ==/UserScript==\n\n"
    + "(function() {\n"
    + "    'use strict';\n\n"
    + "    // Your code here...\n"
    + "})();\n";
  var DEFAULT_METADATA = "// ==UserScript==\n"
    + "// @name         New Userscript\n"
    + "// @namespace    https://jump.local/\n"
    + "// @version      0.1\n"
    + "// @description  try to take over the world!\n"
    + "// @author       You\n"
    + "// @match        *://*/*\n"
    + "// @run-at       document-end\n"
    + "// @grant        none\n"
    + "// ==/UserScript==\n\n";

  function parseMeta(code) {
    if (typeof code !== 'string' || !code) return null;
    var lines = code.split(/\r?\n/);
    var inMeta = false;
    var seen = false;
    var meta = {
      name: '', namespace: '', version: '', description: '', author: '', license: '', icon: '',
      matches: [], includes: [], excludes: [], excludesMatch: [], grants: [], requires: [],
      resources: {}, runAt: '', noframes: false, downloadURL: '', updateURL: '', supportURL: '',
      homepageURL: '', raw: {}
    };
    for (var i = 0; i < lines.length; i++) {
      var line = lines[i].trim();
      if (!inMeta) {
        if (line === META_START) {
          inMeta = true;
          seen = true;
        }
        continue;
      }
      if (line === META_END) break;
      if (line.indexOf('//') !== 0) continue;
      var body = line.substring(2).trim();
      if (!body || body.charAt(0) !== '@') continue;
      var sp = body.search(/\s/);
      var key = (sp < 0 ? body.substring(1) : body.substring(1, sp)).toLowerCase();
      var val = sp < 0 ? '' : body.substring(sp + 1).trim();
      switch (key) {
        case 'name': meta.name = val; break;
        case 'namespace': meta.namespace = val; break;
        case 'version': meta.version = val; break;
        case 'description': meta.description = val; break;
        case 'author': meta.author = val; break;
        case 'license': meta.license = val; break;
        case 'icon': meta.icon = val; break;
        case 'match': if (val) meta.matches.push(val); break;
        case 'include': if (val) meta.includes.push(val); break;
        case 'exclude': if (val) meta.excludes.push(val); break;
        case 'exclude-match': if (val) meta.excludesMatch.push(val); break;
        case 'run-at': meta.runAt = val; break;
        case 'noframes': meta.noframes = true; break;
        case 'grant': if (val) meta.grants.push(val); break;
        case 'require': if (val) meta.requires.push(val); break;
        case 'resource':
          var rm = /^(\S+)\s+(.+)$/.exec(val);
          if (rm) meta.resources[rm[1]] = rm[2];
          break;
        case 'downloadurl': meta.downloadURL = val; break;
        case 'updateurl': meta.updateURL = val; break;
        case 'supporturl': meta.supportURL = val; break;
        case 'homepageurl': meta.homepageURL = val; break;
        default:
          if (!meta.raw[key]) meta.raw[key] = [];
          meta.raw[key].push(val);
          break;
      }
    }
    if (!seen) return null;
    return meta;
  }

  function escapeRe(s) {
    return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  }

  function matchesPattern(pattern, url) {
    if (!pattern || !url) return false;
    var pat = String(pattern).trim();
    if (!pat) return false;
    if (pat === '*' || pat === '<all_urls>' || pat === '*://*/*' || pat === '*://*' || /^\*:\/\/\*\/\.?$/.test(pat)) {
      return true;
    }
    if (pat.charAt(0) === '/' && pat.length > 2) {
      var last = pat.lastIndexOf('/');
      if (last > 0) {
        try {
          return new RegExp(pat.substring(1, last), pat.substring(last + 1)).test(url);
        } catch (e) {
        }
      }
    }
    if (pat.indexOf('://') > 0) {
      var idx = pat.indexOf('://');
      var pscheme = pat.substring(0, idx).toLowerCase();
      var rest = pat.substring(idx + 3);
      var slash = rest.indexOf('/');
      var phost = slash >= 0 ? rest.substring(0, slash) : rest;
      var ppath = slash >= 0 ? rest.substring(slash) : '/*';
      var m = /^([a-z][a-z0-9+.-]*):\/\/([^\/?#]*)([^?#]*)?/i.exec(url);
      if (!m) return false;
      var scheme = m[1].toLowerCase();
      var host = m[2].toLowerCase();
      var hostNoPort = host;
      var colon = host.lastIndexOf(':');
      if (colon >= 0 && host.indexOf(']') < colon) hostNoPort = host.substring(0, colon);
      if (pscheme !== '*' && pscheme !== scheme) return false;
      var phostLower = phost.toLowerCase();
      var pcolon = phostLower.indexOf(':');
      if (pcolon >= 0) phostLower = phostLower.substring(0, pcolon);
      if (phostLower === '*') {
      } else if (phostLower.indexOf('*.') === 0) {
        var base = phostLower.substring(2);
        if (!(hostNoPort === base || hostNoPort.slice(-base.length - 1) === '.' + base)) return false;
      } else if (hostNoPort !== phostLower) {
        return false;
      }
      var path = m[3] || '/';
      var rx = '^';
      for (var i = 0; i < ppath.length; i++) {
        var ch = ppath.charAt(i);
        rx += ch === '*' ? '.*' : escapeRe(ch);
      }
      rx += '$';
      try {
        return new RegExp(rx).test(path);
      } catch (e) {
        return false;
      }
    }
    var grx = '^' + escapeRe(pat).replace(/\\\*/g, '.*') + '$';
    try {
      return new RegExp(grx).test(url);
    } catch (e) {
      return false;
    }
  }

  function scriptMatches(meta, url) {
    if (!meta) return false;
    var pos = meta.matches.concat(meta.includes);
    if (!pos.length) return false;
    var hit = false;
    for (var i = 0; i < pos.length; i++) {
      if (matchesPattern(pos[i], url)) {
        hit = true;
        break;
      }
    }
    if (!hit) return false;
    var neg = meta.excludes.concat(meta.excludesMatch);
    for (var j = 0; j < neg.length; j++) {
      if (matchesPattern(neg[j], url)) return false;
    }
    if (meta.noframes && window.top !== window.self) return false;
    return true;
  }

  window.JumpUserScripts = {
    parseMeta: parseMeta,
    matchesPattern: matchesPattern,
    scriptMatches: scriptMatches,
    DEFAULT_TEMPLATE: DEFAULT_TEMPLATE,
    DEFAULT_METADATA: DEFAULT_METADATA
  };
})();

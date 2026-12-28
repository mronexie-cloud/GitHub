/*
 * 双语翻译 网页脚本（本 App 独立编写）
 * 思路：找到网页里的“段落”（只含文字和行内元素的块），
 * 滚动到附近时才翻译（省流量），把译文插在原段落的下面。
 * 翻译由 App 的 BT 对象完成：BT.translate(批次号, JSON 文本数组) -> window.__bt.done(批次号, 译文数组)
 */
(function () {
  if (window.__bt) { window.__bt.start(window.__btConfig); return; }

  var INLINE = {A:1,SPAN:1,B:1,STRONG:1,EM:1,I:1,U:1,S:1,SMALL:1,SUB:1,SUP:1,LABEL:1,FONT:1,MARK:1,
    ABBR:1,TIME:1,Q:1,CITE:1,BR:1,IMG:1,VAR:1,WBR:1,BDI:1,BDO:1,DEL:1,INS:1,CODE:1,KBD:1,SAMP:1,PICTURE:1};
  var SKIP = {SCRIPT:1,STYLE:1,NOSCRIPT:1,TEMPLATE:1,PRE:1,TEXTAREA:1,INPUT:1,SELECT:1,OPTION:1,SVG:1,
    CANVAS:1,VIDEO:1,AUDIO:1,IFRAME:1,MATH:1,HEAD:1,LINK:1,META:1,OBJECT:1,EMBED:1};

  var cfg = window.__btConfig || {};
  var nextId = 1, nextBatch = 1;
  var els = {}, queue = [], pending = {}, pendingCount = 0;
  var running = false, io = null, mo = null, flushTimer = null, scanTimer = null;

  function injectCss() {
    if (document.getElementById('bt-style')) return;
    var s = document.createElement('style');
    s.id = 'bt-style';
    s.textContent = [
      '.bt-trans{display:block !important;margin:.35em 0 .15em !important;line-height:1.55;word-break:break-word;white-space:pre-wrap;}',
      'html.bt-st-underline .bt-trans{text-decoration:underline dashed rgba(242,107,29,.8);text-underline-offset:4px;}',
      'html.bt-st-bg .bt-trans{background:rgba(242,107,29,.14);border-radius:4px;padding:2px 5px;}',
      'html.bt-st-soft .bt-trans{opacity:.72;}',
      'html.bt-only .bt-host{font-size:0 !important;}',
      'html.bt-only .bt-host > :not(.bt-trans){display:none !important;}',
      'html.bt-only .bt-host > .bt-trans{margin:0 !important;}'
    ].join('\n');
    (document.head || document.documentElement).appendChild(s);
  }

  function isTrans(n) { return n.classList && n.classList.contains('bt-trans'); }

  // 元素里有没有“含文字的块级子元素”
  function hasBlockChild(el) {
    for (var c = el.firstElementChild; c; c = c.nextElementSibling) {
      if (SKIP[c.tagName] || isTrans(c)) continue;
      if (!INLINE[c.tagName]) { if (c.textContent.trim()) return true; }
      else if (c.firstElementChild && hasBlockChild(c)) return true;
    }
    return false;
  }

  function noTranslate(el) {
    return el.getAttribute('translate') === 'no' || (el.classList && el.classList.contains('notranslate')) ||
      el.isContentEditable || el.getAttribute('aria-hidden') === 'true';
  }

  function scan(root) {
    if (!root) return;
    var stack = [root];
    while (stack.length) {
      var el = stack.pop();
      for (var c = el.firstElementChild; c; c = c.nextElementSibling) {
        if (SKIP[c.tagName] || isTrans(c) || c.hasAttribute('data-bt') || noTranslate(c)) continue;
        var blockChild = hasBlockChild(c);
        if (!blockChild && !INLINE[c.tagName]) consider(c);
        else if (!blockChild && INLINE[c.tagName]) {
          // 块元素里直接放着的长链接 / 长文字
          if (c.textContent.trim().length > 24) consider(c);
        } else stack.push(c);
      }
    }
  }

  // 已经是目标语言的段落不用翻译
  function sameLang(t) {
    var tg = cfg.target || 'zh-CN';
    var letters = t.match(/\p{L}/gu);
    if (!letters) return true;
    var n = letters.length;
    function count(re) { var m = t.match(re); return m ? m.length : 0; }
    if (tg.indexOf('zh') === 0) return count(/[一-鿿]/g) / n > 0.5 && count(/[぀-ヿ]/g) === 0;
    if (tg === 'ja') return count(/[぀-ヿ]/g) > 0;
    if (tg === 'ko') return count(/[가-힯]/g) / n > 0.5;
    if (tg === 'th') return count(/[฀-๿]/g) / n > 0.5;
    if (tg === 'ru') return count(/[Ѐ-ӿ]/g) / n > 0.5;
    if (tg === 'ar') return count(/[؀-ۿ]/g) / n > 0.5;
    if (tg === 'my') return count(/[က-႟]/g) / n > 0.5;
    if (tg === 'hi' || tg === 'ne') return count(/[ऀ-ॿ]/g) / n > 0.5;
    return false; // 拉丁字母的语言交给翻译服务判断
  }

  function textOf(el) {
    var t = (el.innerText || '').trim();
    return t.length > 4000 ? t.slice(0, 4000) : t;
  }

  function consider(el) {
    var t = textOf(el);
    if (t.length < 2 || !/\p{L}/u.test(t) || sameLang(t)) return;
    var id = String(nextId++);
    el.setAttribute('data-bt', id);
    els[id] = el;
    if (io) io.observe(el);
  }

  function onIntersect(entries) {
    for (var i = 0; i < entries.length; i++) {
      var e = entries[i];
      if (!e.isIntersecting) continue;
      io.unobserve(e.target);
      var id = e.target.getAttribute('data-bt');
      if (id && els[id] && !e.target.__btQueued) { e.target.__btQueued = true; queue.push(id); }
    }
    if (!flushTimer) flushTimer = setTimeout(flush, 120);
  }

  function report() { try { BT.status(pendingCount); } catch (e) {} }

  function flush() {
    flushTimer = null;
    if (!running) return;
    while (queue.length) {
      var ids = [], texts = [], chars = 0;
      while (queue.length && ids.length < 25 && chars < 6000) {
        var id = queue.shift(), el = els[id];
        if (!el || !el.isConnected) continue;
        var t = textOf(el);
        if (!t) continue;
        ids.push(id); texts.push(t); chars += t.length;
      }
      if (!ids.length) break;
      var b = 'b' + (nextBatch++);
      pending[b] = ids;
      pendingCount += ids.length;
      console.log('[BT] send ' + b + ': ' + ids.length);
      try { BT.translate(b, JSON.stringify(texts)); }
      catch (e) { delete pending[b]; pendingCount -= ids.length; }
    }
    report();
  }

  function norm(s) { return s.replace(/\s+/g, ' ').trim().toLowerCase(); }

  function done(b, results) {
    var ids = pending[b];
    if (!ids) return;
    delete pending[b];
    pendingCount = Math.max(0, pendingCount - ids.length);
    report();
    if (!running) return;
    if (!results) {
      // 这一批失败了：几秒后重新排队，滑到时再试
      var failed = ids.slice();
      setTimeout(function () {
        if (!running || !io) return;
        failed.forEach(function (id) { var el = els[id]; if (el && el.isConnected) { el.__btQueued = false; io.observe(el); } });
      }, 4000);
      return;
    }
    for (var i = 0; i < ids.length; i++) {
      var el = els[ids[i]], tr = results[i];
      if (!el || !tr || !el.isConnected) continue;
      if (norm(tr) === norm(textOf(el))) continue;
      for (var c = el.firstElementChild; c; c = c.nextElementSibling) { if (isTrans(c)) { c.remove(); break; } }
      var f = document.createElement('font');
      f.className = 'bt-trans';
      f.setAttribute('translate', 'no');
      f.style.fontSize = getComputedStyle(el).fontSize;
      f.textContent = tr;
      el.appendChild(f);
      el.classList.add('bt-host');
    }
  }

  function applyMode() {
    var h = document.documentElement;
    h.classList.toggle('bt-only', cfg.mode === 'only');
    ['underline', 'bg', 'soft'].forEach(function (s) { h.classList.toggle('bt-st-' + s, cfg.style === s); });
  }

  function onMutate(muts) {
    for (var i = 0; i < muts.length; i++) {
      var added = muts[i].addedNodes;
      for (var j = 0; j < added.length; j++) {
        var n = added[j];
        if (n.nodeType === 1 && !isTrans(n)) {
          clearTimeout(scanTimer);
          scanTimer = setTimeout(function () { if (running) scan(document.body); }, 400);
          return;
        }
      }
    }
  }

  function start(c) {
    if (c) cfg = c;
    running = true;
    injectCss();
    applyMode();
    if (!io) io = new IntersectionObserver(onIntersect, { rootMargin: '800px 0px' });
    scan(document.body);
    console.log('[BT] start: ' + Object.keys(els).length + ' paragraphs');
    if (!mo && document.body) {
      mo = new MutationObserver(onMutate);
      mo.observe(document.body, { childList: true, subtree: true });
    }
  }

  function stop() {
    running = false;
    if (io) { io.disconnect(); io = null; }
    if (mo) { mo.disconnect(); mo = null; }
    document.querySelectorAll('.bt-trans').forEach(function (n) { n.remove(); });
    document.querySelectorAll('[data-bt]').forEach(function (n) {
      n.removeAttribute('data-bt'); n.classList.remove('bt-host'); n.__btQueued = false;
    });
    els = {}; queue = []; pending = {}; pendingCount = 0;
    var h = document.documentElement;
    ['bt-only', 'bt-st-underline', 'bt-st-bg', 'bt-st-soft'].forEach(function (k) { h.classList.remove(k); });
    report();
  }

  window.__bt = {
    start: start,
    stop: stop,
    done: done,
    setConfig: function (c) { for (var k in c) cfg[k] = c[k]; applyMode(); }
  };
  start(cfg);
})();

'use strict';
/*
 * Continuous reader. The whole book is one scrolling page of <section>s, one per chapter, and only
 * the chapters around the screen have content. The others are empty boxes of the right (measured) or
 * likely (estimated) height. The browser's scroll anchoring keeps the text on screen in place when
 * something above it changes height, so loading never moves the page.
 *
 * Every chapter lives in its own shadow root: styles of one chapter cannot affect another.
 */
const Reader = (() => {
  const light = location.search === '?light'; // a phone with little memory
  const LOAD_AHEAD = light ? 2 : 3; // screens
  const KEEP = light ? 4 : 7; // screens; chapters further away than this are emptied to free memory
  const host = window.Host || {};
  const call = (name, ...args) => { if (host[name]) host[name](...args); };
  const root = document.documentElement;
  const main = document.getElementById('book');
  const scroller = document.scrollingElement;

  let chapters = [];
  let pxPerByte = 0.35;
  let measured = 0;
  let restoring = false;

  // ---- Styles -------------------------------------------------------------------------------

  const base = new CSSStyleSheet();
  base.replaceSync(`
    :host { font-size: var(--size); line-height: var(--line); color: var(--fg); }
    .ebk-html { display: flow-root; font-size: 1em; }
    .ebk-body { display: flow-root; margin: 0 !important; padding: 0 var(--right) 1.5em var(--left) !important;
      background: none !important; min-height: 0 !important; }
    p, li, dd, blockquote, .ebk-body > div { line-height: var(--line) !important; }
    .ebk-body { font-weight: var(--weight); }
    b, strong, th, h1, h2, h3, h4, h5, h6 { font-weight: var(--bold); }
    img, svg, video { max-width: 100% !important; height: auto !important; max-height: var(--fit, 96vh); object-fit: contain; }
    table { max-width: 100%; } pre { white-space: pre-wrap; }
    a { color: var(--link); }
    ::highlight(hl-pink) { background: rgba(232, 93, 138, .4); }
    ::highlight(hl-green) { background: rgba(79, 174, 90, .4); }
    ::highlight(hl-blue) { background: rgba(61, 148, 217, .4); }
    ::highlight(hl-purple) { background: rgba(142, 107, 217, .4); }
    .ebk-p > * { text-indent: 0; }
    .ebk-t > h1, .ebk-t > h2, .ebk-t > h3, .ebk-t > h4, .ebk-t > h5, .ebk-t > h6 { text-align: start; }
    .ebk-br::before { content: '\\A'; white-space: pre; }
    ::highlight(found) { background: rgba(255, 193, 7, .45); }
    ::highlight(tts) { background: rgba(255, 193, 7, .3); }
    ::highlight(word) { background: #f9c846; color: #1b1b1b; }
  `);
  const dark = new CSSStyleSheet();
  dark.replaceSync('.ebk-body, .ebk-body *:not(a):not(a *) { color: var(--fg) !important; background-color: transparent !important; }');

  // What the reader chose; it wins over the styles of the book.
  const user = new CSSStyleSheet();
  const adopt = (el, css) => { el.shadowRoot.adoptedStyleSheets = [base, ...css, user, ...(isDark ? [dark] : [])]; };

  const sheets = new Map(); // path -> Promise<CSSStyleSheet|null>, shared by all chapters
  const fontCss = document.head.appendChild(document.createElement('style'));
  const seenFonts = new Set();

  const enc = (path) => '/b/' + path.split('/').map(encodeURIComponent).join('/');
  function resolve(basePath, href) {
    try {
      const u = new URL(href, 'https://x/' + basePath.split('/').map(encodeURIComponent).join('/'));
      if (u.host !== 'x') return null;
      return { path: decodeURIComponent(u.pathname.slice(1)), hash: decodeURIComponent(u.hash.slice(1)) };
    } catch (e) { return null; }
  }

  function rewriteCss(css, path) {
    css = css.replace(/\/\*[\s\S]*?\*\//g, '');
    css = css.replace(/url\(\s*(['"]?)([^'")]+)\1\s*\)/gi, (m, q, url) => {
      if (/^data:/i.test(url)) return m;
      const r = resolve(path, url);
      return r ? `url("${enc(r.path)}")` : 'none';
    });
    // @font-face only works at document level, not inside a shadow root.
    css = css.replace(/@font-face\s*\{[^}]*\}/gi, (rule) => {
      if (!seenFonts.has(rule)) { seenFonts.add(rule); fontCss.append(rule); }
      return '';
    });
    // The chosen weight moves the book's regular and bold text together.
    css = css.replace(/(font-weight\s*:\s*)(?:(normal|400)|bold|700)\b/gi, (m, name, normal) => `${name}var(--${normal ? 'weight' : 'bold'})`);
    // The reader has the last word on where lines begin and end.
    css = css.replace(/(text-(?:align|align-last|indent)\s*:[^;}!]*)!\s*important/gi, '$1');
    css = css.replace(/@page[^{]*\{[^}]*\}/gi, '');
    return css.replace(/(^|[\s,{}>+~])(?::root|(html|body))(?=[\s,.:#{>+~\[])(?![^{}]*[;}])/gi,
      (m, before, tag) => `${before}.ebk-${(tag || 'html').toLowerCase()}`);
  }

  async function cssText(css, path, depth) {
    const imports = [];
    css = css.replace(/@import\s+(?:url\()?\s*['"]?([^'");]+)['"]?\s*\)?[^;]*;/gi, (m, url) => { imports.push(url); return ''; });
    let out = '';
    if (depth < 4) {
      for (const url of imports) {
        const r = resolve(path, url);
        if (r) out += await cssText(await getText(r.path), r.path, depth + 1);
      }
    }
    return out + rewriteCss(css, path);
  }

  const makeSheet = async (css, path) => {
    try { return await new CSSStyleSheet().replace(await cssText(css, path, 0)); } catch (e) { return null; }
  };
  function sheet(path) {
    if (!sheets.has(path)) {
      // One that could not be read is asked for again with the next chapter.
      sheets.set(path, getText(path).then((css) => makeSheet(css, path)).catch(() => { sheets.delete(path); return null; }));
    }
    return sheets.get(path);
  }

  // ---- Loading ------------------------------------------------------------------------------

  /** The file may be out of reach for a moment, which must not leave a chapter empty. */
  async function chapterText(path) {
    let error = null;
    for (const wait of [0, 200, 800]) {
      if (wait) await new Promise((done) => { setTimeout(done, wait); });
      try {
        const text = await getText(path, null);
        if (text !== null) return text;
      } catch (e) { error = e; }
    }
    call('onError', `${path}: ${error || 'not found'}`);
    return '';
  }

  async function getText(path, missing = '') {
    const r = await fetch(enc(path));
    if (!r.ok) return missing;
    const bytes = new Uint8Array(await r.arrayBuffer());
    let charset = 'utf-8';
    if (bytes[0] === 0xff && bytes[1] === 0xfe) charset = 'utf-16le';
    else if (bytes[0] === 0xfe && bytes[1] === 0xff) charset = 'utf-16be';
    else {
      const head = String.fromCharCode(...bytes.subarray(0, 1024));
      const m = /^\s*<\?xml[^>]*encoding=["']([\w-]+)/i.exec(head) || /<meta[^>]*charset=["']?([\w-]+)/i.exec(head)
        || /^@charset "([\w-]+)"/i.exec(head);
      if (m) charset = m[1];
    }
    try { return new TextDecoder(charset).decode(bytes); } catch (e) { return new TextDecoder().decode(bytes); }
  }

  function parse(text) {
    // The XML parser is strict and drops broken books, the HTML parser accepts anything. Only two
    // XHTML habits confuse the latter: self-closed non-void tags and XML declarations.
    text = text.replace(/^\s*<\?xml[^>]*\?>/i, '')
      .replace(/<(a|p|div|span|i|b|em|strong|title|script|style|td|th|li|h[1-6]|sup|sub)(\s[^<>]*)?\/>/gi, '<$1$2></$1>');
    return new DOMParser().parseFromString(text, 'text/html');
  }

  async function build(ch) {
    const doc = parse(await chapterText(ch.path));
    doc.querySelectorAll('script, iframe, object, embed, link[rel~=preload], meta, base').forEach((e) => e.remove());

    const css = [];
    doc.querySelectorAll('link[rel~=stylesheet], style').forEach((e) => {
      if (e.tagName === 'STYLE') css.push(makeSheet(e.textContent, ch.path));
      else { const r = resolve(ch.path, e.getAttribute('href') || ''); if (r) css.push(sheet(r.path)); }
      e.remove();
    });

    const images = [];
    doc.querySelectorAll('img, image, source, video, audio').forEach((e) => {
      const attr = ['src', 'href', 'xlink:href'].find((a) => e.hasAttribute(a));
      const url = attr && e.getAttribute(attr);
      e.removeAttribute('srcset');
      if (!url || /^data:/i.test(url)) return;
      const r = resolve(ch.path, url);
      e.setAttribute(attr, r ? enc(r.path) : '');
      if (r && e.tagName === 'IMG') { e.decoding = 'async'; images.push([e, r.path]); }
    });
    if (images.length) {
      // Reserve the exact space of each picture before it is decoded.
      const sizes = await fetch('/sizes?p=' + encodeURIComponent(JSON.stringify(images.map((i) => i[1])))).then((r) => r.json()).catch(() => []);
      images.forEach(([e], i) => {
        const s = sizes[i];
        if (!s) return;
        const w = parseInt(e.getAttribute('width')), h = parseInt(e.getAttribute('height'));
        const pct = /%/.test((e.getAttribute('width') || '') + (e.getAttribute('height') || ''));
        if (pct && w) e.style.width = e.getAttribute('width');
        if (!(w && h) || pct) {
          const scale = !pct && w ? w / s[0] : !pct && h ? h / s[1] : 1;
          e.setAttribute('width', Math.round(s[0] * scale));
          e.setAttribute('height', Math.round(s[1] * scale));
        }
      });
    }

    paragraphs(doc.body);
    const html = document.createElement('div');
    html.className = 'ebk-html ' + doc.documentElement.className;
    const body = document.createElement('div');
    for (const a of doc.body.attributes) if (/^(id|style|lang|dir|align)$/i.test(a.name)) body.setAttribute(a.name, a.value);
    body.className = 'ebk-body ' + doc.body.className;
    body.append(...doc.body.childNodes);
    html.append(body);
    return { html, body, css: (await Promise.all(css)).filter(Boolean) };
  }

  // ---- Paragraphs ---------------------------------------------------------------------------
  // Books write paragraphs as p, as div, or as one block with empty lines in it. What is found here gets
  // the alignment (ebk-t) and the first-line indent (ebk-p) of the reader. Headings, pictures, tables
  // and separators such as * * * stay as the book has them.

  const HOLDS_BLOCKS = 'p,div,h1,h2,h3,h4,h5,h6,li,blockquote,table,section,article';
  const LETTER = /[\p{L}\p{N}]/u;
  const INNER = HOLDS_BLOCKS + ',ul,ol,dl,pre,figure,hr';
  const isBreak = (n) => n && n.nodeName === 'BR';
  function beside(n, way) {
    do n = n[way]; while (n && (n.nodeType === 8 || (n.nodeType === 3 && !n.data.trim())));
    return n;
  }

  function paragraphs(body) {
    for (const e of body.querySelectorAll('[style*="important"]')) {
      e.setAttribute('style', e.getAttribute('style').replace(/(text-(?:align|align-last|indent)\s*:[^;!]*)!\s*important/gi, '$1'));
    }
    for (const e of [body, ...body.querySelectorAll('p, div, li, dd, dt, blockquote, section, article, center')]) {
      const own = [...e.childNodes].some((n) => (n.nodeType === 3 ? LETTER.test(n.data)
        : n.nodeType === 1 && !n.matches(INNER) && !n.querySelector(INNER) && LETTER.test(n.textContent)));
      if (!own || e.closest('pre, h1, h2, h3, h4, h5, h6')) continue;
      e.classList.add('ebk-t');
      if (e.closest('li, dt, td, th, figure')) continue;
      e.classList.add('ebk-p');
      flush(e);
      // Loose text after a heading or another block is a paragraph too, but no first line to the browser.
      let after = false;
      for (const n of [...e.childNodes]) {
        if (n.nodeType === 1 && (n.matches(INNER) || n.querySelector(INNER))) after = true;
        else if (after && !isBreak(n) && (n.nodeType === 1 || (n.nodeType === 3 && n.data.trim()))) {
          after = false;
          if (!LETTER.test(n.textContent)) continue;
          const start = document.createElement('span');
          start.className = 'ebk-in';
          n.before(start);
          blank(n);
        }
      }
      // An empty line inside a block begins a new paragraph. The second break becomes one with an indent;
      // one element for another, so that the places kept in the book still hold.
      for (const br of e.querySelectorAll('br')) {
        const next = beside(br, 'nextSibling');
        if (!next || isBreak(next) || next.className === 'ebk-in' || !isBreak(beside(br, 'previousSibling'))) continue;
        const start = document.createElement('span');
        start.className = 'ebk-br';
        br.replaceWith(start);
        blank(next);
      }
    }
  }

  /** Hard spaces that stand in for an indent would add to the real one. Same length, so the offsets hold. */
  function blank(n) {
    while (n && n.nodeType === 1) n = n.firstChild;
    if (n && n.nodeType === 3) n.data = n.data.replace(/^[\s\u00a0\u2000-\u200a\u3000]+/, (s) => ' '.repeat(s.length));
  }
  const flush = (e) => {
    let n = e.firstChild;
    if (n && n.nodeType === 3 && !n.data.replace(/[ \t\r\n]/g, '')) n = n.nextSibling;
    blank(n);
  };

  /** Lines the book itself puts in the middle or to the right, such as titles, have no first line to indent. */
  function findMiddle(content) {
    if (!keepsAlign) return;
    for (const e of content.body.parentNode.querySelectorAll('.ebk-p')) {
      e.classList.toggle('ebk-mid', /center|right|end/.test(getComputedStyle(e).textAlign));
    }
  }

  // Before Chrome 79 a picture without a height takes no space until it is decoded, whatever its
  // attributes say. The chapter would then grow while it is read.
  const KNOWS_RATIO = CSS.supports('aspect-ratio', '1');
  function reserve(html) {
    const waiting = [...html.querySelectorAll('img[width][height]')].filter((e) => !e.complete);
    const heights = waiting.map((e) => e.clientWidth * e.getAttribute('height') / e.getAttribute('width'));
    waiting.forEach((e, i) => {
      if (!(heights[i] > 0 && heights[i] < Infinity)) return;
      e.style.setProperty('height', heights[i] + 'px', 'important');
      const free = () => e.style.removeProperty('height');
      e.addEventListener('load', free, { once: true });
      e.addEventListener('error', free, { once: true });
    });
  }

  function load(i) {
    const ch = chapters[i];
    if (!ch) return Promise.resolve(false);
    if (!ch.loading) {
      ch.loading = build(ch).then((content) => {
        if (!ch.loading) return false; // unloaded meanwhile
        ch.content = content;
        const el = ch.el;
        const rect = el.getBoundingClientRect();
        // The top of the screen shows this very box while still empty (very fast fling). The browser
        // would keep the top of the box and push the rest away.
        const shown = !restoring && rect.top < 0 && rect.bottom > 0;
        const shadow = el.shadowRoot || el.attachShadow({ mode: 'open' });
        adopt(el, content.css);
        shadow.textContent = '';
        shadow.append(content.html);
        el.style.height = '';
        findMiddle(content);
        if (!KNOWS_RATIO) reserve(content.html);
        if (shown) {
          const now = el.getBoundingClientRect();
          // The text below it stays where it is. With nothing else on screen, the relative place does.
          scroller.scrollTop += rect.bottom < innerHeight ? now.bottom - rect.bottom : now.top - rect.top * now.height / rect.height;
        }
        paint();
        ch.height = el.offsetHeight;
        if (measured < 5 && ch.size > 2000) {
          measured++;
          pxPerByte += (ch.height / ch.size - pxPerByte) / measured;
        }
        return true;
      }).catch((e) => {
        ch.loading = null; // tried again when it is needed next
        call('onError', String(e));
        return false;
      });
    }
    return ch.loading;
  }

  function unload(ch) {
    if (!ch.content) return;
    ch.height = ch.el.offsetHeight;
    ch.el.style.height = ch.height + 'px';
    ch.el.shadowRoot.textContent = '';
    ch.el.shadowRoot.adoptedStyleSheets = [];
    ch.content = null;
    ch.loading = null;
    paint();
  }

  const near = new IntersectionObserver((entries) => {
    if (restoring) return;
    for (const e of entries) if (e.isIntersecting && !chapters[e.target.index].content) load(e.target.index).then(() => inTurn(hold));
  }, { rootMargin: LOAD_AHEAD * 100 + '% 0px' });
  const far = new IntersectionObserver((entries) => {
    for (const e of entries) {
      if (e.isIntersecting || e.target.index === speaking) continue;
      // Noted before a jump, it may be the very chapter that is now on screen.
      const r = e.target.getBoundingClientRect();
      if (r.bottom < -KEEP * innerHeight || r.top > (KEEP + 1) * innerHeight) unload(chapters[e.target.index]);
    }
  }, { rootMargin: KEEP * 100 + '% 0px' });

  // ---- Position -----------------------------------------------------------------------------
  // A place is {c: chapter, e: index of an element in it, f: fraction of that element above the top
  // edge}. It survives any change of font, size or screen.

  // The app keeps the margins above and below the page outside of it.
  const topInset = () => 0;

  function chapterAt(y) {
    let lo = 0, hi = chapters.length - 1;
    while (lo < hi) {
      const mid = (lo + hi) >> 1;
      if (chapters[mid].el.getBoundingClientRect().bottom <= y) lo = mid + 1; else hi = mid;
    }
    return lo;
  }

  /** The first element at the top of the screen, the innermost one that is a whole paragraph if there is any. */
  function topElement(ch, top) {
    let first = null;
    for (let y = top; y < innerHeight; y += 12) {
      const hit = ch.el.shadowRoot.elementFromPoint(pageWidth() / 2, y);
      if (!hit || hit === ch.content.body || !ch.content.body.contains(hit)) continue;
      if (!hit.querySelector(HOLDS_BLOCKS)) return hit;
      first = first || hit;
    }
    return first;
  }

  function place() {
    const top = topInset() + 1;
    const c = chapterAt(top);
    const ch = chapters[c];
    if (!ch || !ch.content) return { c, e: -1, f: 0 };
    const el = topElement(ch, top);
    const index = el ? Array.prototype.indexOf.call(ch.content.body.getElementsByTagName('*'), el) : -1;
    const r = (el || ch.el).getBoundingClientRect();
    // Below zero when the edge lies in the gap above the element, so that coming back moves nothing.
    return { c, e: index, f: r.height ? (top - r.top) / r.height : 0 };
  }

  const elementOf = (ch, id) => ch.content.html.querySelector(`[id="${CSS.escape(id)}"], [name="${CSS.escape(id)}"]`);

  let goes = 0;
  /** True once it is there. */
  async function go(p) {
    if (!chapters.length) return false;
    unmark();
    const mine = ++goes;
    const c = Math.min(Math.max(p.c | 0, 0), chapters.length - 1);
    restoring = true;
    try {
      await load(c);
      if (mine !== goes) return false; // asked to go somewhere else meanwhile
      const ch = chapters[c];
      let el = ch.el;
      let below = 0;
      if (ch.content) {
        if (p.t >= 0) {
          el = textRange(ch, p.t, p.n || 1);
          if (p.n) lightUp('found', el);
          if (!paged) below = innerHeight * 0.2;
        } else if (p.id) el = elementOf(ch, p.id) || el;
        else if (p.e >= 0) el = ch.content.body.getElementsByTagName('*')[p.e] || el;
      }
      const r = el.getBoundingClientRect();
      // place() measures one pixel below the edge.
      scroller.scrollTop += r.top + ('f' in p ? p.f * r.height - 1 : 0) - topInset() - below;
      // The browser cannot hold the page while a chapter fills in that the top edge runs through.
      for (let i = c - 1; i >= 0 && chapters[i + 1].el.getBoundingClientRect().top > topInset(); i--) {
        await loadInPlace(i, ch);
        if (mine !== goes) return false;
      }
      if (paged) { await settle(); await openRight(); }
    } finally {
      if (mine === goes) restoring = false;
    }
    // Neighbours load after the jump, off screen.
    near.disconnect();
    chapters.forEach((x) => near.observe(x.el));
    if (chapters[c] && chapters[c].content) report();
    return true;
  }

  /** Like go(), and tells the app which place was left, unless that is still where it was on the screen. */
  async function jump(p) {
    if (!chapters.length) return;
    hold();
    const left = place();
    const at = reached(left)[0];
    const ch = chapters[left.c];
    const el = (left.e >= 0 && ch.content.body.getElementsByTagName('*')[left.e]) || ch.el;
    const y = el.getBoundingClientRect().top;
    if (!await go(p)) return;
    if (el.isConnected && Math.abs(el.getBoundingClientRect().top - y) < 4) return;
    call('onJumped', JSON.stringify(left), at);
  }

  let reportTimer = 0;
  let lastPlace = null;
  let drifts = false;
  function report() {
    clearTimeout(reportTimer);
    reportTimer = 0;
    if (restoring || !chapters.length) return;
    const p = place();
    const ch = chapters[p.c];
    if (!ch || !ch.content) return;
    lastPlace = p;
    const at = reached(p);
    call('onPlace', JSON.stringify(p), at[0], at.length > 1 ? at[1] : -1);
  }

  /** How far into the book the page with the place p is, and the one on the right if there is one. */
  function reached(p) {
    const at = [progress(p.c, topInset())];
    if (right.shown) at.push(progress(chapterAt(topInset() + right.by + 1), topInset() + right.by));
    // The page with the last line, as that one cannot always reach the top of the screen.
    if (atEnd()) at[at.length - 1] = 1;
    return at;
  }

  /** How far into the book the height y is, which runs through chapter c. */
  function progress(c, y) {
    const r = chapters[c].el.getBoundingClientRect();
    const total = chapters.reduce((s, x) => s + x.size, 0) || 1;
    const before = chapters.slice(0, c).reduce((s, x) => s + x.size, 0);
    const inside = r.height ? Math.min(1, Math.max(0, (y - r.top) / r.height)) : 0;
    return Math.min(1, (before + inside * chapters[c].size) / total);
  }

  /** The last line of the book is on screen. */
  function atEnd() {
    const last = chapters[chapters.length - 1];
    const end = last.el.getBoundingClientRect().bottom;
    return !!last.content && (end <= (paged ? cut + 2 : innerHeight + 4) || (spread && right.shown && end - right.by <= right.cut + 2));
  }

  addEventListener('scroll', () => { if (!restoring && !reportTimer) reportTimer = setTimeout(report, drifts ? 2000 : 250); }, { passive: true });
  /** The app scrolls the page by itself, without a stop: measuring the place is work and need not be done all the time. */
  function drifting(on) {
    if (drifts === on) return;
    drifts = on;
    clearTimeout(reportTimer);
    reportTimer = 0;
    if (!on && chapters.length && !restoring) report();
  }

  // The page is about to be left: nothing scrolled in the last moment is lost.
  document.addEventListener('visibilitychange', () => { if (document.hidden && chapters.length && !restoring) report(); });

  // ---- Turning pages ------------------------------------------------------------------------
  // The text stays one long column. A page is what fits between the insets without cutting a line;
  // the strips cover the rest. So both ways of reading share places, loading and memory.

  let paged = false;
  let cut = 0; // where the page ends on the screen
  const strips = ['above', 'below'].map((id) => document.getElementById(id));

  const pageEnd = () => innerHeight - 8;

  // Two pages beside each other when the screen is wide. The column is the left one. The right one is a copy
  // of the chapters in it, moved up to where the left one ends.
  let spread = false;
  const NARROWEST = 560; // The app turns the paper by the same rule, see Spreads.fit
  function fitSpread() {
    spread = paged && innerWidth > innerHeight && innerWidth >= NARROWEST;
    root.classList.toggle('spread', spread);
    if (!spread) closeRight();
  }
  const pageWidth = () => (spread ? innerWidth / 2 : innerWidth);
  const right = {
    el: document.getElementById('right'),
    twins: new Map(), // chapter -> { content, host }
    shown: false,
    by: 0, // how much further down the column it begins
    cut: 0, // where it ends on the screen
  };

  function twin(ch) {
    const old = right.twins.get(ch);
    const same = old && old.content === ch.content;
    const host = same ? old.host : document.createElement('div');
    if (!same) host.attachShadow({ mode: 'open' }).append(ch.content.html.cloneNode(true));
    host.index = ch.el.index;
    adopt(host, ch.content.css);
    return { content: ch.content, host };
  }

  function closeRight() {
    right.shown = false;
    right.twins.clear();
    right.el.textContent = '';
  }

  /** Fills the right page from where the left one ends; not further than [most] of the screen. */
  async function openRight(most = Infinity) {
    if (!spread || atEndOf(cut)) { closeRight(); return; }
    const top = topInset();
    const from = pin, end = cut, at = scroller.scrollTop;
    scroller.scrollTop += cut - top;
    await settle(true);
    right.cut = Math.min(cut, most);
    const seen = new Map();
    for (let i = chapterAt(top + 1); i < chapters.length; i++) {
      const ch = chapters[i], y = ch.el.getBoundingClientRect().top;
      if (y >= right.cut) break;
      if (!ch.content) continue;
      const t = twin(ch);
      t.host.style.top = y + 'px';
      seen.set(ch, t);
    }
    // Hosts that stay are not taken out: they would have to be laid out again.
    for (const child of [...right.el.children]) if (![...seen.values()].some((t) => t.host === child)) child.remove();
    for (const t of seen.values()) if (!t.host.isConnected) right.el.append(t.host);
    right.twins = seen;
    right.el.style.height = right.cut + 'px';
    const there = from.el.getBoundingClientRect().top;
    scroller.scrollTop += there - from.top;
    right.by = from.top - there;
    if (!from.el.isConnected) { scroller.scrollTop = at; right.by = cut - top; }
    right.shown = true;
    showPage(end);
    for (const [name, range] of lit) lightUp(name, range);
    paint();
  }

  const atEndOf = (end) => {
    const last = chapters[chapters.length - 1];
    return !!last.content && last.el.getBoundingClientRect().bottom <= end + 2;
  };

  // ---- Marked text --------------------------------------------------------------------------

  const lit = new Map(); // name of the highlight -> what it marks in the column

  function lightUp(name, range) {
    if (!window.CSS || !CSS.highlights) return;
    if (!range) { lit.delete(name); CSS.highlights.delete(name); return; }
    lit.set(name, range);
    const copy = copyOf(range);
    CSS.highlights.set(name, copy ? new Highlight(range, copy) : new Highlight(range));
  }

  /** The same text on the right page. */
  function copyOf(range) {
    if (!right.shown) return null;
    const root = range.startContainer.getRootNode();
    for (const [ch, { content, host }] of right.twins) {
      if (root !== ch.el.shadowRoot || !content.html.contains(range.startContainer) || !content.html.contains(range.endContainer)) continue;
      const find = (node) => {
        const steps = [];
        for (let n = node; n !== content.html; n = n.parentNode) steps.push(Array.prototype.indexOf.call(n.parentNode.childNodes, n));
        return steps.reduceRight((n, i) => n && n.childNodes[i], host.shadowRoot.firstChild);
      };
      const from = find(range.startContainer), to = find(range.endContainer);
      if (!from || !to) return null;
      const copy = document.createRange();
      copy.setStart(from, range.startOffset);
      copy.setEnd(to, range.endOffset);
      return copy;
    }
    return null;
  }

  function showPage(end) {
    cut = end;
    strips[0].style.height = topInset() + 'px';
    strips[1].style.height = innerHeight - end + 'px';
    const ch = chapters[chapterAt(topInset() + 1)];
    const el = (ch.content && topElement(ch, topInset() + 1)) || ch.el;
    pin = { el, top: el.getBoundingClientRect().top };
  }

  /** The browser keeps the page in place while chapters load above it, but only roughly: puts it back exactly. */
  let pin = null;
  function hold() {
    if (!paged || !pin || !pin.el.isConnected) return;
    const off = pin.el.getBoundingClientRect().top - pin.top;
    if (off) scroller.scrollTop += off;
  }

  /** Boxes of the lines and pictures that the horizontal line at y runs through. */
  function crossing(y) {
    const ch = chapters[chapterAt(y)];
    if (!ch || !ch.content) return [];
    const blocks = new Set();
    for (const x of [0.12, 0.3, 0.5, 0.7, 0.88]) {
      let hit = ch.el.shadowRoot.elementFromPoint(pageWidth() * x, y);
      while (hit && !isPicture(hit) && hit !== ch.content.body && getComputedStyle(hit).display.startsWith('inline')) hit = hit.parentElement;
      if (hit) blocks.add(hit);
    }
    const out = [];
    const range = document.createRange();
    const add = (rect, spare) => { if (rect.top + spare < y - 0.5 && rect.bottom - spare > y + 0.5) out.push(rect); };
    for (const el of blocks) {
      if (isPicture(el)) { add(el.getBoundingClientRect(), 0); continue; }
      const pitch = parseFloat(getComputedStyle(el).lineHeight) || Infinity;
      for (const node of el.childNodes) {
        if (node.nodeType === 3 ? !node.data.trim() : node.nodeType !== 1 || node.matches(BLOCKS) || node.querySelector(BLOCKS)) continue;
        range.selectNode(node);
        // The boxes of neighbouring lines overlap when lines are set close.
        for (const rect of range.getClientRects()) add(rect, Math.max(0, rect.height - pitch) / 2);
      }
    }
    return out;
  }
  const isPicture = (el) => /^(img|svg|video|image|canvas)$/i.test(el.tagName);

  const frame = () => new Promise((done) => { requestAnimationFrame(done); setTimeout(done, 50); });

  /** Loads a chapter without moving what is on screen. */
  async function loadInPlace(i, fixed) {
    if (!chapters[i] || chapters[i].content) return;
    const y = fixed.el.getBoundingClientRect().top;
    await load(i);
    await frame();
    scroller.scrollTop += fixed.el.getBoundingClientRect().top - y;
  }

  /** Starts the page with a whole line, unless it does already, and finds where it ends. */
  async function settle(aligned = false) {
    root.style.setProperty('--fit', Math.max(100, pageEnd() - topInset()) + 'px');
    const top = topInset();
    const fixed = chapters[chapterAt(top + 1)];
    await load(fixed.el.index);
    for (let i = fixed.el.index + 1; i < chapters.length && chapters[i].el.getBoundingClientRect().top < pageEnd(); i++) await loadInPlace(i, fixed);
    const start = aligned ? top : Math.min(top, ...crossing(top).map((r) => r.top));
    if (top - start < (pageEnd() - top) / 2) scroller.scrollTop += start - top;

    let end = pageEnd();
    for (let k = 0; k < 6; k++) {
      const line = Math.min(...crossing(end).map((r) => r.top));
      if (line >= end) break;
      // Taller than a page: cut it after all.
      if (line < top + (pageEnd() - top) * 0.4) { end = pageEnd(); break; }
      end = line;
    }
    // A chapter begins on a page of its own.
    const next = chapters[chapterAt(top + 2) + 1];
    if (next) end = Math.min(end, Math.max(next.el.getBoundingClientRect().top, top + 1));
    showPage(end);
  }

  /** True when there was a page to turn to. */
  async function turnNow(forward) {
    hold();
    const top = topInset();
    if (forward) {
      if (atEnd()) return false;
      scroller.scrollTop += right.shown ? right.by + right.cut - top : cut - top;
      await settle(true);
      await openRight();
    } else {
      if (!await turnBack()) return false;
      if (spread) {
        // This is the right page of the two, unless the book begins with it.
        const end = cut;
        await openRight(await turnBack() ? end : Infinity);
      }
    }
    report();
    return true;
  }

  /** One page back. */
  async function turnBack() {
    const top = topInset();
    if (scroller.scrollTop < 1) return false;
    const here = chapters[chapterAt(top + 2)];
    // At the start of a chapter the page before is the end of the last one.
    const before = here.el.getBoundingClientRect().top >= top - 2 ? chapters[here.el.index - 1] : here;
    if (!before) return false;
    await loadInPlace(before.el.index, here);
    const old = scroller.scrollTop;
    scroller.scrollTop -= pageEnd() - top;
    const from = before.el.getBoundingClientRect().top;
    if (from > top) scroller.scrollTop += from - top;
    else {
      const line = Math.max(top, ...crossing(top).map((r) => r.bottom));
      if (line - top < (pageEnd() - top) / 2) scroller.scrollTop += line - top;
    }
    showPage(Math.min(pageEnd(), top + old - scroller.scrollTop));
    return true;
  }

  // The app shows the turning of the paper itself, over the page.
  let leaving = null;

  /** Turns the page and tells the app once it is there. */
  function flip(id, forward, byHand) {
    if (!(byHand && (hadSelection || selection()))) unmark();
    return inTurn(async () => {
      let moved = false;
      if (paged && chapters.length && !(byHand && (hadSelection || selection()))) {
        hold();
        leaving = { pin, cut, forward, right: right.shown ? right.cut : Infinity };
        moved = await turnNow(forward);
      }
      call('onTurned', id, moved);
    });
  }

  /** The paper was let go and fell back: the page is again exactly what it was before flip(). */
  function unturn(id) {
    return inTurn(async () => {
      const from = leaving;
      leaving = null;
      if (from && from.pin && from.pin.el.isConnected) {
        scroller.scrollTop += from.pin.el.getBoundingClientRect().top - from.pin.top;
        showPage(from.cut);
        await openRight(from.right);
        report();
      } else if (from) {
        await turnNow(!from.forward);
      }
      call('onTurned', id, true);
    });
  }

  function turn(forward) {
    unmark();
    return inTurn(() => {
      if (!chapters.length) return null;
      if (paged) return turnNow(forward);
      // The last lines stay in sight, so that the eye finds where it was.
      scrollBy({ top: (forward ? 0.88 : -0.88) * innerHeight, behavior: 'smooth' });
      return null;
    });
  }

  /** Goes to where the next chapter of the table of contents begins, or back to where this one or the one before does. */
  function chapter(forward) {
    return inTurn(async () => {
      if (!chapters.length) return;
      const top = topInset();
      const here = chapterAt(top + 1);
      // Without a table of contents every file is a chapter.
      const idsIn = (c) => (Object.keys(starts).length ? starts[c] || [] : ['']);
      for (let c = here; c >= 0 && c < chapters.length; c += forward ? 1 : -1) {
        if (!idsIn(c).length) continue;
        await load(c);
        const ch = chapters[c];
        const found = idsIn(c)
          .map((id) => ({ id, el: id && ch.content ? elementOf(ch, id) : ch.el }))
          .filter((s) => s.el)
          .map((s) => ({ id: s.id, y: s.el.getBoundingClientRect().top - top }))
          .filter((s) => c !== here || (forward ? s.y > 4 : s.y < -4))
          .sort((a, b) => a.y - b.y);
        if (found.length) return go({ c, id: found[forward ? 0 : found.length - 1].id });
      }
      if (!forward) await go({ c: 0 });
    });
  }

  let swipes = true;
  let touch = null;
  addEventListener('pointerdown', (ev) => { touch = ev.isPrimary ? { x: ev.clientX, y: ev.clientY } : null; });
  addEventListener('pointerup', (ev) => {
    if (!paged || !swipes || !touch || hadSelection || selection()) return;
    const dx = ev.clientX - touch.x, dy = ev.clientY - touch.y;
    touch = null;
    if (Math.max(Math.abs(dx), Math.abs(dy)) > 40) call('onSwipe', Math.abs(dx) > Math.abs(dy) ? dx < 0 : dy < 0);
  });
  addEventListener('resize', () => { fitSpread(); if (paged && lastPlace) inTurn(() => go(lastPlace)); });

  // ---- Settings -----------------------------------------------------------------------------

  let isDark = false;
  let keepsAlign = true;

  /** Applies s without moving the page. Only styles; settings() keeps the place. */
  function applyStyles(s) {
    if ('paged' in s) {
      paged = !!s.paged;
      root.classList.toggle('paged', paged);
      if (!paged) root.style.removeProperty('--fit');
    }
    fitSpread();
    if ('swipe' in s) swipes = s.swipe;
    for (const k of ['bg', 'fg', 'link', 'size', 'line', 'left', 'right', 'weight', 'bold']) {
      if (k in s) root.style.setProperty('--' + k, s[k]);
    }
    if ('css' in s) {
      user.replaceSync(s.css);
      const kept = keepsAlign;
      keepsAlign = !s.aligned;
      if (keepsAlign && !kept) {
        for (const ch of chapters) if (ch.content) findMiddle(ch.content);
        right.twins.clear(); // copied without these marks
      }
    }
    if ('dark' in s && s.dark !== isDark) {
      isDark = s.dark;
      for (const ch of chapters) if (ch.content) adopt(ch.el, ch.content.css);
    }
  }

  // A font must be there before the text is laid out with it, or the page would shift afterwards.
  // Fonts of the phone and added ones are declared only while they are in use.
  let faces = null;
  function loadFont({ font: family, faces: css = '' }) {
    const old = faces;
    if (css !== (old ? old.textContent : '')) {
      faces = css ? document.head.appendChild(document.createElement('style')) : null;
      if (faces) faces.textContent = css;
    }
    const loaded = family
      ? Promise.all(['', 'italic '].map((style) => document.fonts.load(`${style}16px ${family}`, 'aạ'))).catch(() => {})
      : Promise.resolve();
    // The old one stays until the text no longer needs it: the page must not move before its place is known.
    return loaded.then(() => () => { if (old && old !== faces) old.remove(); });
  }

  // One at a time: each change measures the place before it moves anything.
  let pending = Promise.resolve();
  function inTurn(change) {
    pending = pending.then(change).catch((e) => call('onError', String(e)));
    return pending;
  }

  let wanted = null;
  /** A slider sends many of these in a row: only the latest one waiting is applied. */
  function settings(s) {
    wanted = s;
    return inTurn(async () => {
      if (!wanted) return;
      const next = wanted;
      wanted = null;
      const dropOldFont = await loadFont(next);
      const p = chapters.length ? place() : null;
      applyStyles(next);
      dropOldFont();
      if (p) await go(p);
    });
  }

  // ---- Reading aloud ------------------------------------------------------------------------

  const BLOCKS = 'p,h1,h2,h3,h4,h5,h6,li,blockquote,td,th,dt,dd,pre,div,figcaption,caption,center,section,article,aside,header,footer';
  const segmenter = window.Intl && Intl.Segmenter ? new Intl.Segmenter('vi', { granularity: 'sentence' }) : null;
  /** Letters read in one go. Voices refuse more than 4000, and a skip should not jump over half a page. */
  const LONGEST = 500;
  let speaking = -1;
  let ranges = [];
  /** For each of the ranges, the range of the letters from one place of what the voice was given to another. */
  let words = [];

  /** Text that is read without a stop, as [offset, node] and the whole of it: a paragraph, or what stands between two. */
  function passages(body) {
    const out = [];
    let block = null, now = null;
    const walker = document.createTreeWalker(body, NodeFilter.SHOW_TEXT | NodeFilter.SHOW_ELEMENT);
    for (let n = walker.nextNode(); n; n = walker.nextNode()) {
      if (n.nodeType === 1) {
        if ((n.tagName === 'BR' || n.className === 'ebk-br') && now) now.text += '\n';
        else if (n.tagName === 'HR') now = null;
        continue;
      }
      const its = n.parentElement.closest(BLOCKS) || body;
      if (!now || its !== block) {
        if (!n.data.trim()) continue;
        block = its;
        now = { text: '', nodes: [] };
        out.push(now);
      }
      now.nodes.push([now.text.length, n]);
      // A line that ends in the file does not end on the page. Same length, so the offsets hold.
      now.text += n.data.replace(/\s/g, ' ');
    }
    // A forced line break ends a sentence, unless the next line clearly goes on with it.
    for (const p of out) p.text = p.text.replace(/\n(?=\s*[\p{Ll},;:.!?…)])/gu, ' ');
    return out;
  }

  /** Cuts what is too long to be read in one go, where a voice would pause. */
  function* parts(text) {
    for (const { index, segment } of segmenter ? segmenter.segment(text) : [{ index: 0, segment: text }]) {
      let from = 0;
      while (segment.length - from > LONGEST) {
        const head = segment.slice(from, from + LONGEST);
        const at = Math.max(head.lastIndexOf(', '), head.lastIndexOf('; '), head.lastIndexOf(': '));
        const length = (at > LONGEST / 2 ? at : Math.max(head.lastIndexOf(' '), -1)) + 1 || LONGEST;
        yield [index + from, segment.slice(from, from + length)];
        from += length;
      }
      yield [index + from, segment.slice(from)];
    }
  }

  /** What the voice is given of [segment], and where in it each of those letters stands. */
  function spoken(segment) {
    let clean = '';
    const from = [];
    for (let i = 0; i < segment.length; i++) {
      // Marks for hyphenation would be spelled out by some voices.
      if (/[\u00ad\u200b]/.test(segment[i])) continue;
      const space = /\s/.test(segment[i]);
      if (space && (!clean || clean.endsWith(' '))) continue;
      clean += space ? ' ' : segment[i];
      from.push(i);
    }
    return { clean: clean.trimEnd(), from };
  }

  /** One after the other, as finding them all takes a while in a long chapter. Leaves out the passages that [skips] agrees to. */
  function* sentences(ch, skips = () => false) {
    for (const { text, nodes } of passages(ch.content.body)) {
      if (skips(nodes)) continue;
      const at = (offset) => {
        let k = nodes.length - 1;
        while (k > 0 && nodes[k][0] > offset) k--;
        return [nodes[k][1], Math.min(offset - nodes[k][0], nodes[k][1].length)];
      };
      for (const [index, segment] of parts(text)) {
        const { clean, from } = spoken(segment);
        if (!/[\p{L}\p{N}]/u.test(clean)) continue;
        const range = document.createRange();
        range.setStart(...at(index + segment.search(/\S/)));
        range.setEnd(...at(index + segment.trimEnd().length));
        const word = (start, end) => {
          const first = from[start], last = from[Math.min(end, clean.length) - 1];
          if (first === undefined || last === undefined || last < first) return null;
          const letters = document.createRange();
          letters.setStart(...at(index + first));
          const [node, offset] = at(index + last);
          letters.setEnd(node, offset + 1);
          return letters;
        };
        yield { text: clean, range, word };
      }
    }
  }

  let starts = {};
  /** For each id of an element in the chapter, the first of the ranges in or after it. An empty id is the beginning. */
  const firstSentences = (ch, ids) => ids.map((id) => {
    if (!id) return 0;
    const el = elementOf(ch, id);
    return el ? ranges.findIndex((r) => el.compareDocumentPosition(r.startContainer) & Node.DOCUMENT_POSITION_FOLLOWING) : -1;
  });

  /** Hands the sentences of a chapter to the app, from the first one on screen when [visible]. */
  async function speak(c, visible) {
    if (visible) c = chapterAt(topInset() + 1);
    if (c >= chapters.length) { call('onSentences', -1, 0, '[]', '[]'); return; }
    speaking = c;
    // The page cannot be touched while it is read, so nothing on it may stay selected.
    if (visible) getSelection().removeAllRanges();
    await load(c);
    const ch = chapters[c];
    const list = ch.content ? [...sentences(ch)] : [];
    ranges = list.map((s) => s.range);
    words = list.map((s) => s.word);
    let from = 0;
    if (visible) {
      from = ranges.findIndex((r) => r.getBoundingClientRect().bottom > topInset() + 4);
      if (from < 0) { speak(c + 1, false); return; }
    }
    call('onSentences', c, from, JSON.stringify(list.map((s) => s.text)), JSON.stringify(ch.content ? firstSentences(ch, starts[c] || []) : []));
  }

  function mark(i) {
    if (!window.CSS || !CSS.highlights) return;
    lightUp('word', null);
    lightUp('tts', ranges[i]);
    if (ranges[i]) follow(ranges[i]);
  }

  /** The voice has come to these letters of the sentence. Not every voice tells. */
  function markWord(i, start, end) {
    // Unseen, the start of each sentence is enough to keep the place.
    if (!window.CSS || !CSS.highlights || document.hidden || !words[i]) return;
    const r = words[i](start, end);
    if (!r) return;
    lightUp('word', r);
    follow(r);
  }

  /** On one of the pages on screen. */
  function isOnPage(r) {
    const { top } = r.getBoundingClientRect();
    if (right.shown && top - right.by >= topInset() - 2 && top - right.by < right.cut - 2) return true;
    return top >= topInset() - 2 && top < cut - 2;
  }

  /** Brings what is being read on screen. */
  function follow(r) {
    if (paged) {
      if (!isOnPage(r)) {
        inTurn(async () => {
          // An earlier word may have turned the page already.
          if (isOnPage(r)) return;
          scroller.scrollTop += r.getBoundingClientRect().top - topInset();
          await settle();
          await openRight();
          report();
        });
      }
      return;
    }
    const b = r.getBoundingClientRect();
    // With the screen off nothing is drawn, so nothing would glide or report where it went.
    if (document.hidden) { scroller.scrollTop += b.top - innerHeight * 0.25; report(); return; }
    if (b.top < topInset() || b.bottom > innerHeight * 0.85) scrollTo({ top: scroller.scrollTop + b.top - innerHeight * 0.25, behavior: 'smooth' });
  }

  function stopSpeaking() {
    speaking = -1;
    ranges = [];
    words = [];
    lightUp('tts', null);
    lightUp('word', null);
  }

  // ---- Selection ----------------------------------------------------------------------------

  /** One for each chapter on the page: the document's own does not see into them. */
  function selections() {
    const roots = [...chapters.filter((ch) => ch.content).map((ch) => ch.el), ...right.el.children].map((el) => el.shadowRoot);
    return [...roots.map((shadow) => shadow.getSelection && shadow.getSelection()), getSelection()].filter(Boolean);
  }

  /** The selected text, null when there is none. */
  const selection = () => { const s = selected(); return s && String(s); };

  function selected() {
    return selections().find((s) => s.rangeCount && String(s)) || null;
  }

  // ---- Highlights ---------------------------------------------------------------------------
  // The app keeps them as {id, c: chapter, t: first letter, n: length, color}, counted like in search().

  const COLORS = ['pink', 'green', 'blue', 'purple'];
  const LONGEST_QUOTE = 2000;
  let marks = [];
  let painted = []; // [mark, range] of all that can be on screen, on both pages

  function highlights(list) {
    marks = list;
    paint();
  }

  /** Colors the marked text of the chapters that are loaded. */
  function paint() {
    if (!window.CSS || !CSS.highlights) return;
    painted = [];
    for (const mark of marks) {
      const ch = chapters[mark.c];
      if (!ch || !ch.content) continue;
      if (mark.content !== ch.content) {
        mark.content = ch.content;
        mark.range = textRange(ch, mark.t, mark.n);
      }
      painted.push([mark, mark.range]);
      const copy = copyOf(mark.range);
      if (copy) painted.push([mark, copy]);
    }
    for (const color of COLORS) {
      const its = painted.filter(([mark]) => mark.color === color).map(([, range]) => range);
      if (!its.length) { CSS.highlights.delete('hl-' + color); continue; }
      const all = new Highlight(...its);
      all.priority = -1; // the sentence being read and a found word lie above
      CSS.highlights.set('hl-' + color, all);
    }
  }

  /**
   * What to keep of the selected text, together with the highlights it touches: they become one. Null when
   * nothing is selected; without a place when this WebView is too old to show highlights.
   */
  function marking() {
    const s = selected();
    if (!s) return null;
    if (!window.CSS || !CSS.highlights) return {};
    const range = s.getRangeAt(0);
    const host = range.startContainer.getRootNode().host;
    const ch = host && chapters[host.index];
    if (!ch || !ch.content) return null;
    // On the right page it is a copy with the same letters.
    const body = host.shadowRoot.querySelector('.ebk-body');
    const until = (node, offset) => {
      const before = document.createRange();
      before.selectNodeContents(body);
      if (before.comparePoint(node, offset) < 0) return 0;
      if (before.comparePoint(node, offset) === 0) before.setEnd(node, offset);
      return String(before).length;
    };
    const text = body.textContent;
    let from = until(range.startContainer, range.startOffset), to = until(range.endContainer, range.endOffset);
    while (from < to && /\s/.test(text[from])) from++;
    while (to > from && /\s/.test(text[to - 1])) to--;
    if (from >= to) return null;
    const touched = marks.filter((m) => m.c === host.index && m.t < to && m.t + m.n > from);
    from = Math.min(from, ...touched.map((m) => m.t));
    to = Math.max(to, ...touched.map((m) => m.t + m.n));
    const quote = quoted(textRange(ch, from, to - from));
    return {
      c: host.index, t: from, n: to - from, f: from / text.length,
      text: quote.length > LONGEST_QUOTE ? quote.slice(0, LONGEST_QUOTE - 1).trimEnd() + '…' : quote,
    };
  }

  /** The words of a range. Paragraphs that follow each other without a space in the file get one. */
  function quoted(range) {
    let out = '', block = null;
    const walker = document.createTreeWalker(range.commonAncestorContainer, NodeFilter.SHOW_TEXT);
    for (let n = walker.currentNode.nodeType === 3 ? walker.currentNode : walker.nextNode(); n; n = walker.nextNode()) {
      if (!range.intersectsNode(n)) continue;
      const its = n.parentElement.closest(BLOCKS);
      if (its !== block) out += ' ';
      block = its;
      out += n.data.slice(n === range.startContainer ? range.startOffset : 0, n === range.endContainer ? range.endOffset : n.length);
    }
    return out.replace(/[\u00ad\u200b]/g, '').replace(/\s+/g, ' ').trim();
  }

  /** The highlight at a point of the screen. */
  function markAt(ev) {
    const host = ev.composedPath().find((n) => n.shadowRoot);
    if (!host || (paged && ev.clientY > (host.parentNode === right.el ? right.cut : cut))) return null;
    const holds = (r) => ev.clientX >= r.left && ev.clientX <= r.right && ev.clientY >= r.top && ev.clientY <= r.bottom;
    const hit = painted.find(([, range]) => range.startContainer.getRootNode() === host.shadowRoot
      && holds(range.getBoundingClientRect()) && [...range.getClientRects()].some(holds));
    return hit ? hit[0] : null;
  }

  // ---- Searching ----------------------------------------------------------------------------

  const REMOVED = 'script, iframe, object, embed, link, style, meta, base';
  const folded = new Map();

  /** One letter in lower case, without its accents unless [marks]; empty for an accent standing alone. */
  function fold(c, marks) {
    if (c < '\u0080') return c.toLowerCase();
    if (marks) return c.toLowerCase();
    let f = folded.get(c);
    if (f === undefined) {
      f = c.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace('đ', 'd');
      folded.set(c, f);
    }
    return f;
  }

  /** The text as it is compared, and for each of its letters the offset in the original. */
  function comparable(text, marks) {
    const map = [];
    let out = '', space = true;
    for (let i = 0; i < text.length; i++) {
      const c = text[i];
      if (/\s/.test(c)) {
        if (!space) { out += ' '; map.push(i); }
        space = true;
        continue;
      }
      const f = fold(c, marks);
      if (!f) continue;
      space = false;
      out += f;
      for (let k = 0; k < f.length; k++) map.push(i);
    }
    return { text: out, map };
  }

  const MOST = 200;
  let searching = 0;

  /** Looks through the whole book, chapter by chapter, and hands over what it finds on the way. */
  async function search(id, query) {
    searching = id;
    // Typed with accents, it means these accents.
    const marks = /[\p{M}đ]/iu.test(query.normalize('NFD'));
    const wanted = comparable(query.normalize('NFC'), marks).text.trim();
    let count = 0;
    for (let c = 0; wanted && c < chapters.length && count <= MOST; c++) {
      const doc = parse(await getText(chapters[c].path));
      if (searching !== id) return;
      doc.querySelectorAll(REMOVED).forEach((e) => e.remove());
      const text = doc.body.textContent;
      const { text: hay, map } = comparable(text, marks);
      const found = [];
      for (let at = hay.indexOf(wanted); at >= 0 && count <= MOST; at = hay.indexOf(wanted, at + wanted.length)) {
        if (++count > MOST) break;
        const from = map[at], to = map[at + wanted.length - 1] + 1;
        const clean = (s) => s.replace(/\s+/g, ' ');
        found.push({
          place: { c, t: from, n: to - from }, chapter: c, f: from / Math.max(1, text.length),
          before: clean(text.slice(Math.max(0, from - 40), from)), match: clean(text.slice(from, to)), after: clean(text.slice(to, to + 60)),
        });
      }
      if (found.length) call('onFound', id, JSON.stringify(found));
    }
    call('onSearched', id, count > MOST);
  }

  /** The letters from offset [at] of the text of a chapter, as counted by search(). */
  function textRange(ch, at, length) {
    const range = document.createRange();
    range.selectNodeContents(ch.content.body);
    const walker = document.createTreeWalker(ch.content.body, NodeFilter.SHOW_TEXT);
    let before = 0, started = false;
    for (let n = walker.nextNode(); n; n = walker.nextNode()) {
      const end = before + n.length;
      if (!started && at < end) { range.setStart(n, at - before); started = true; }
      if (started && at + length <= end) { range.setEnd(n, at + length - before); break; }
      before = end;
    }
    if (!started) range.collapse(true);
    return range;
  }

  function unmark() {
    lightUp('found', null);
  }

  // ---- Bookmarks ----------------------------------------------------------------------------

  /** Hands over the place on screen with its first words. */
  function bookmark() {
    const p = place();
    const isAbove = (nodes) => {
      const all = document.createRange();
      all.setStart(nodes[0][1], 0);
      all.setEnd(nodes[nodes.length - 1][1], nodes[nodes.length - 1][1].length);
      return all.getBoundingClientRect().bottom <= topInset() + 4;
    };
    let text = '';
    // The end of a chapter may have only empty space left on screen.
    for (let c = p.c; c <= p.c + 1 && chapters[c] && chapters[c].content && !text; c++) {
      let seen = false;
      for (const s of sentences(chapters[c], isAbove)) {
        seen = seen || s.range.getBoundingClientRect().bottom > topInset() + 4;
        if (seen) text += (text ? ' ' : '') + s.text;
        if (text.length >= 120) break;
      }
    }
    call('onBookmark', JSON.stringify(p), text.length > 160 ? text.slice(0, 159).trimEnd() + '…' : text);
  }

  // ---- Links --------------------------------------------------------------------------------

  /** Lets go of the words that a long press selected on the way to what a longer one does. */
  function unselect() {
    for (const s of selections()) s.removeAllRanges();
  }

  // The tap that closes a selection does nothing else.
  let hadSelection = false;
  document.addEventListener('pointerdown', () => { hadSelection = !!selection(); }, true);

  document.addEventListener('click', (ev) => {
    if (hadSelection) { ev.preventDefault(); return; }
    const a = ev.composedPath().find((n) => n.tagName && n.tagName.toLowerCase() === 'a');
    const href = a && (a.getAttribute('href') || a.getAttribute('xlink:href'));
    if (!href) {
      const mark = markAt(ev);
      if (mark) { call('onHighlight', mark.id); return; }
      unmark();
      call('onTap', ev.clientX / innerWidth, ev.clientY / innerHeight);
      return;
    }
    ev.preventDefault();
    const c = a.getRootNode().host.index;
    const r = resolve(chapters[c].path, href);
    const target = r ? chapters.findIndex((ch) => ch.path === r.path) : -1;
    if (target >= 0) inTurn(() => jump({ c: target, id: r.hash }));
  });

  // ---- Start --------------------------------------------------------------------------------

  async function open(book) {
    restoring = true;
    try {
      if (book.settings) { await loadFont(book.settings); applyStyles(book.settings); }
      starts = book.starts || {};
      marks = book.highlights || [];
      chapters = book.chapters.map((c, i) => {
        const el = document.createElement('section');
        el.index = i;
        return { path: c.p, size: Math.max(c.s, 1), el, content: null, loading: null, height: 0 };
      });
      const start = book.place || { c: 0, e: -1, f: 0 };
      // The first chapter shown calibrates the estimates of all others.
      const first = chapters[Math.min(start.c, chapters.length - 1)];
      main.append(...chapters.map((c) => c.el));
      await load(first.el.index);
      for (const c of chapters) if (!c.content) c.el.style.height = Math.max(200, Math.round(c.size * pxPerByte)) + 'px';
      await go(start);
      chapters.forEach((c) => far.observe(c.el));
      call('onReady');
    } finally {
      restoring = false;
    }
  }

  history.scrollRestoration = 'manual';
  fetch('/book.json').then((r) => r.json()).then(open).catch((e) => call('onError', String(e)));

  return {
    go: (p) => inTurn(() => go(p)), jump: (p) => inTurn(() => jump(p)), turn, flip, unturn, chapter, search, bookmark, settings, speak, mark, markWord, stopSpeaking, place, selection, unselect,
    highlights, marking, drifting,
    state: () => ({ loaded: chapters.filter((c) => c.content).map((c) => c.el.index), total: chapters.length }),
  };
})();

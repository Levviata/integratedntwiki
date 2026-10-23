// Browser-level test of the Phase 8.5 page scripts (capture / restore / context hook) in a real Chromium.
// Runs the exact script text the mod ships (via tools/MarkerScriptsDump.java), wrapped the way PageQuery wraps it.
//   NODE_PATH=<global node_modules> node tools/marker_scripts_test.js <classes dir with compiled Marker*.class + MarkerScriptsDump>
const { chromium } = require('playwright');
const { spawnSync } = require('child_process');

const CP = process.argv[2] || '/tmp/o2';
function dump(...args) {
  const r = spawnSync('java', ['-cp', CP, 'MarkerScriptsDump', ...args], { encoding: 'utf8' });
  if (r.status !== 0) throw new Error('java failed: ' + r.stderr);
  return r.stdout;
}
// identical to PageQuery.ask's wrapper (minus the console.log that carries the answer back)
const wrap = body => `(function(){var r='';try{r=String((function(){${body}})());}catch(e){r='';}return r;})()`;

let checks = 0, failures = 0;
function check(what, ok, extra) { checks++; if (!ok) { failures++; console.log('FAIL: ' + what + (extra !== undefined ? '  -> ' + extra : '')); } }
function eq(what, a, b) { check(what, a === b, JSON.stringify(a) + ' != ' + JSON.stringify(b)); }
function near(what, a, b, tol) { check(what, Math.abs(a - b) <= tol, a + ' vs ' + b + ' (tol ' + tol + ')'); }

const CAPTURE_VIEW = wrap(dump('capture', 'false'));
const CAPTURE_CLICK = wrap(dump('capture', 'true'));
const HOOK = dump('hook');
const f = s => Object.fromEntries(s.split('&').filter(x => x.includes('=')).map(kv => { const i = kv.indexOf('='); return [kv.slice(0, i), decodeURIComponent(kv.slice(i + 1))]; }));
const restoreScript = answer => wrap(dump('restore', answer));

const LOREM = 'lorem ipsum dolor sit amet consectetur adipiscing elit sed do eiusmod tempor incididunt ut labore et dolore magna aliqua ';
function pageHtml(o = {}) {
  const sections = o.sections ?? 12, per = o.per ?? 8, legacy = !!o.legacy, noHeads = !!o.noHeads;
  let h = `<!doctype html><html><head><meta charset=utf-8><title>Test page - Wiki</title><style>
    html{scroll-padding-top:50px;scroll-behavior:smooth} body{margin:0;font:16px/1.5 sans-serif;overflow-anchor:none}
    #hdr{position:sticky;top:0;height:50px;background:#ccc;z-index:5}
    #side{position:fixed;left:0;top:60px;width:180px}
    #content{margin-left:200px;max-width:${o.width ?? 700}px}
    p{margin:0 0 14px} .mw-editsection{font-size:12px}
  </style></head><body><header id="hdr">Header <ul><li>Personal item</li></ul></header>
  <nav id="side"><h2 id="mw-toc-heading">Contents</h2><ul><li>Toc item 1</li><li>Toc item 2</li></ul></nav>
  <div id="content"><h1 id="firstHeading">Page Title</h1><div id="bodyContent"><div id="mw-content-text">
  <p>Intro paragraph before any heading. ${LOREM.repeat(3)}</p>`;
  for (let s = 1; s <= sections; s++) {
    const id = o.ids ? o.ids(s) : 'Sec_' + s;
    if (!noHeads) h += legacy
      ? `<h2><span class="mw-headline" id="${id}">Section ${s}</span><span class="mw-editsection">[edit]</span></h2>`
      : `<div class="mw-heading mw-heading2"><h2 id="${id}">Section ${s}</h2><span class="mw-editsection">[edit]</span></div>`;
    for (let p = 1; p <= per; p++) {
      h += `<p>Section ${s} paragraph ${p}: ${LOREM.repeat(1 + (p * s) % 4)}end ${s}.${p}</p>`;
      if (p === 3) h += `<ul><li>List ${s}.a item</li><li>List ${s}.b item<ul><li>Nested ${s}.b1 item</li></ul></li></ul>`;
      if (p === 5) h += `<table><tr><td>Cell ${s}.1 text</td><td>Cell ${s}.2 text</td></tr></table>`;
    }
    if (o.dupe && (s === 3 || s === 7)) h += `<p>Repeated paragraph in two sections</p>`;
  }
  return h + `</div></div></div>${o.extra ?? ''}</body></html>`;
}

// the block under the reference line, found independently of the shipped capture code
const BLOCK_AT_LINE = `(function(){var pad=parseFloat(getComputedStyle(document.documentElement).scrollPaddingTop)||0;
  var all=document.getElementById('content').querySelectorAll('p,li,dd,dt,td,th,pre,blockquote,figcaption,caption,h1,h2,h3,h4,h5,h6');
  for(var i=0;i<all.length;i++){var e=all[i];if(e.querySelector('p,li,dd,dt,td,th,pre,blockquote,figcaption,caption,h1,h2,h3,h4,h5,h6'))continue;
    var r=e.getBoundingClientRect();if(r.height>0&&r.bottom>pad+2)return e.textContent.replace(/\\s+/g,' ').trim().substring(0,120);}return '';})()`;
const sy = p => p.evaluate('window.pageYOffset');
const scrollTo = (p, y) => p.evaluate(`window.scrollTo({top:${y},behavior:'instant'})`);
async function load(ctx, html, vp) {
  const p = await ctx.newPage();
  if (vp) await p.setViewportSize(vp);
  await p.setContent(html, { waitUntil: 'load' });
  return p;
}
const sleep = ms => new Promise(r => setTimeout(r, ms));
// a new document, like a reload or the next session: setContent keeps the old scroll offset, so put it back at the top
async function fresh(p, html) {
  await p.setContent(html, { waitUntil: 'load' });
  await scrollTo(p, 0);
  eq('(harness) fresh document is at the top', await sy(p), 0);
}

(async () => {
  const browser = await chromium.launch();
  const ctx = await browser.newContext({ viewport: { width: 1000, height: 700 } });

  // ---- T1: capture at many scroll positions, "reload", restore -> same place (smooth-scroll CSS on)
  {
    const html = pageHtml();
    const p = await load(ctx, html);
    const max = await p.evaluate('document.documentElement.scrollHeight-innerHeight');
    for (const y of [0, 137, 1234, 2500, 4000, Math.floor(max / 2), max]) {
      await scrollTo(p, y);
      const ans = await p.evaluate(CAPTURE_VIEW);
      const c = f(ans);
      const want = await sy(p);
      await fresh(p, html); // a fresh document, like a reload / next session
      eq(`T1 fresh page starts at top (y=${y})`, await sy(p), 0);
      const q = await p.evaluate(restoreScript(ans));
      await sleep(30);
      near(`T1 restore y=${y}`, await sy(p), want, 2);
      check(`T1 quality is exact (y=${y})`, q === 'exact', q);
      check(`T1 the block text was read (y=${y})`, y === 0 || y === max ? true : c.t.length > 5, c.t);
      if (y === 1234) { check('T1 anchor is a section id', /^Sec_\d+$/.test(c.a), c.a); check('T1 heading text read', /^Section \d+$/.test(c.h), c.h); }
    }
    await p.close();
  }

  // ---- T2: layout changed (narrower column -> text reflows): the same block of text is at the top
  {
    const p = await load(ctx, pageHtml({ width: 700 }));
    const html2 = pageHtml({ width: 380 });
    for (const y of [900, 2100, 3333, 5000]) {
      await scrollTo(p, y);
      const ans = await p.evaluate(CAPTURE_VIEW), c = f(ans);
      const seen = await p.evaluate(BLOCK_AT_LINE);
      eq(`T2 independent check agrees with capture (y=${y})`, c.t, seen);
      await fresh(p, html2);
      const q = await p.evaluate(restoreScript(ans));
      await sleep(30);
      eq(`T2 same text block at the line after reflow (y=${y})`, await p.evaluate(BLOCK_AT_LINE), c.t);
      eq(`T2 quality (y=${y})`, q, 'exact');
      await fresh(p, pageHtml({ width: 700 }));
    }
    await p.close();
  }

  // ---- T3/T4/T5: fallbacks when the page changed
  {
    const base = pageHtml();
    const p = await load(ctx, base);
    await scrollTo(p, 3000);
    const ans = await p.evaluate(CAPTURE_VIEW), c = f(ans);
    const want = await sy(p);
    // T3 section heading ids gone, text still there -> "text"
    await fresh(p, base.replace(/ id="Sec_\d+"/g, ''));
    let q = await p.evaluate(restoreScript(ans)); await sleep(30);
    eq('T3 quality text', q, 'text'); eq('T3 same block at line', await p.evaluate(BLOCK_AT_LINE), c.t);
    // T4 the paragraph text edited, headings intact -> "section", inside the right section
    const edited = base.split(c.t.slice(0, 20)).join('REWRITTEN TEXT ');
    await fresh(p, edited);
    q = await p.evaluate(restoreScript(ans)); await sleep(30);
    eq('T4 quality section', q, 'section');
    const secTop = await p.evaluate(`document.getElementById(${JSON.stringify(c.a)}).getBoundingClientRect().top+pageYOffset`);
    near('T4 lands in the section at the saved offset', await sy(p), secTop + Number(c.so) - 50, 2);
    // T5 both gone -> ratio
    await fresh(p, edited.replace(/ id="Sec_\d+"/g, ''));
    q = await p.evaluate(restoreScript(ans)); await sleep(30);
    eq('T5 quality approx', q, 'approx');
    const max = await p.evaluate('document.documentElement.scrollHeight-innerHeight');
    near('T5 ratio position', await sy(p), Number(c.r) * max, 3);
    // T5b a page that no longer has that much to scroll: clamped, no crash
    await p.setContent('<!doctype html><html><body><div id=content><p>tiny</p></div></body></html>');
    q = await p.evaluate(restoreScript(ans));
    check('T5b tiny page restore returns a quality and does not throw', q === 'approx', q);
    eq('T5b clamped to 0', await sy(p), 0);
    await p.close();
  }

  // ---- T6: the same paragraph text in two sections -> the right one is chosen
  {
    const html = pageHtml({ dupe: true });
    const p = await load(ctx, html);
    const REP = 'Repeated paragraph in two sections';
    const copyTops = await p.evaluate(`[].slice.call(document.querySelectorAll('p')).filter(function(e){return e.textContent===${JSON.stringify(REP)};}).map(function(e){return Math.round(e.getBoundingClientRect().top+pageYOffset);})`);
    eq('T6 page has two copies', copyTops.length, 2);
    for (let i = 0; i < 2; i++) {
      const sec = [3, 7][i];
      await fresh(p, html);
      await scrollTo(p, copyTops[i] - 50);
      const ans = await p.evaluate(CAPTURE_VIEW), c = f(ans);
      eq(`T6 captured the repeated paragraph (copy ${i})`, c.t, REP);
      eq(`T6 in section ${sec}`, c.a, 'Sec_' + sec);
      const want = await sy(p);
      await fresh(p, html);
      await p.evaluate(restoreScript(ans)); await sleep(30);
      near(`T6 restored to copy ${i}`, await sy(p), want, 2);
      // heading ids gone: the copy nearest the saved scroll position wins
      await fresh(p, html.replace(/ id="Sec_\d+"/g, ''));
      const q = await p.evaluate(restoreScript(ans)); await sleep(30);
      near(`T6 no anchor: nearest copy (copy ${i})`, await sy(p), want, 2);
      eq(`T6 no anchor: quality text (copy ${i})`, q, 'text');
    }
    await p.close();
  }

  // ---- T7/T8: right-click capture, through the context hook, with a real right click
  {
    const p = await load(ctx, pageHtml());
    await p.evaluate(HOOK);
    await p.evaluate(HOOK); // idempotent: a second load-end injection on the same document must not add a second listener
    eq('T7 hook installed once', await p.evaluate('window.__ntwHook'), true);
    await scrollTo(p, 1500);
    const target = await p.evaluate(`(function(){var all=[].slice.call(document.querySelectorAll('#mw-content-text p')).filter(function(e){var r=e.getBoundingClientRect();return r.top>250&&r.bottom<600;});
      var e=all[0];var r=e.getBoundingClientRect();return {x:r.left+20,y:r.top+8,t:e.textContent.replace(/\\s+/g,' ').trim().substring(0,120)};})()`);
    await p.mouse.click(target.x, target.y, { button: 'right' });
    const ans = await p.evaluate(CAPTURE_CLICK), c = f(ans);
    eq('T7 right-click captured the clicked paragraph', c.t, target.t);
    eq('T7 context offset', c.bo, '-16');
    const html = pageHtml();
    await fresh(p, html);
    const q = await p.evaluate(restoreScript(ans)); await sleep(30);
    eq('T7 exact', q, 'exact');
    const where = await p.evaluate(`(function(){var e=[].slice.call(document.querySelectorAll('p')).filter(function(e){return e.textContent.indexOf(${JSON.stringify(target.t.slice(0, 40))})===0;})[0];return e.getBoundingClientRect().top;})()`);
    near('T7 marked block sits 16px below the sticky header', where, 50 + 16, 2);
    // no right click recorded (or a stale one): the view is used instead
    await p.evaluate('window.__ntwCtx=null');
    await scrollTo(p, 2200);
    const ans2 = await p.evaluate(CAPTURE_CLICK);
    eq('T8 no recorded click -> viewport block', f(ans2).t, await p.evaluate(BLOCK_AT_LINE));
    await p.evaluate('window.__ntwCtx={el:document.body,t:Date.now()-999999}');
    eq('T8 stale click ignored', f(await p.evaluate(CAPTURE_CLICK)).t, await p.evaluate(BLOCK_AT_LINE));
    await p.mouse.click(5, 300, { button: 'right' }); // blank margin: <body>, not inside any text block
    eq('T8 click on blank page area -> viewport block', f(await p.evaluate(CAPTURE_CLICK)).t, await p.evaluate(BLOCK_AT_LINE));
    // a click on a sidebar item is not inside the content: the view is used, never the sidebar text
    await p.evaluate('window.__ntwCtx={el:document.querySelector("#side li"),t:Date.now()}');
    const side = f(await p.evaluate(CAPTURE_CLICK));
    check('T8 sidebar right-click does not capture sidebar text', side.t !== 'Toc item 1', side.t);
    await p.close();
  }

  // ---- T9/T10: late layout shifts are corrected; the user is never fought; the guard ends itself
  {
    const shifted = pageHtml({ extra: `<script>setTimeout(function(){var d=document.createElement('div');d.style.height='320px';d.id='late';var c=document.getElementById('mw-content-text');c.insertBefore(d,c.firstChild);},500)</script>` });
    const plain = pageHtml();
    const p = await load(ctx, plain);
    await scrollTo(p, 2600);
    const ans = await p.evaluate(CAPTURE_VIEW), c = f(ans);
    await fresh(p, shifted); // content grows by 320px 500 ms from now
    await p.evaluate(restoreScript(ans));
    await sleep(1800);
    eq('T9 the marked block is at the line after a late layout shift', await p.evaluate(BLOCK_AT_LINE), c.t);
    await sleep(2000);
    eq('T10 the guard has ended itself', await p.evaluate('window.__ntwGuard'), null);
    // the user takes over: a wheel event ends the guard and the position is left alone afterwards
    await fresh(p, shifted);
    await p.evaluate(restoreScript(ans));
    await p.mouse.move(500, 400); await p.mouse.wheel(0, 40);
    await sleep(1800);
    const after = await sy(p);
    check('T9b user scroll is not fought (not snapped back to the marker)', (await p.evaluate(BLOCK_AT_LINE)) !== c.t, after);
    // restoring twice replaces the first guard
    await fresh(p, plain);
    await p.evaluate(restoreScript(ans));
    const g1 = await p.evaluate('window.__ntwGuard&&(window.__ntwGuard.id=7)');
    await p.evaluate(restoreScript(ans));
    check('T21 second restore replaced the guard', (await p.evaluate('window.__ntwGuard&&window.__ntwGuard.id')) !== 7);
    await p.close();
  }

  // ---- T11: a very long page stays fast
  {
    const big = pageHtml({ sections: 100, per: 50 });
    const p = await load(ctx, big);
    const count = await p.evaluate('document.querySelectorAll("p").length');
    await scrollTo(p, 150000);
    let t0 = Date.now();
    const ans = await p.evaluate(CAPTURE_VIEW);
    const tc = Date.now() - t0, want = await sy(p), c = f(ans);
    await fresh(p, big);
    t0 = Date.now();
    const q = await p.evaluate(restoreScript(ans));
    const tr = Date.now() - t0;
    console.log(`  (T11 ${count} paragraphs, ${want}px deep: capture ${tc} ms, restore ${tr} ms)`);
    check('T11 capture fast', tc < 400, tc); check('T11 restore fast', tr < 600, tr);
    eq('T11 exact', q, 'exact'); await sleep(30); near('T11 position', await sy(p), want, 2);
    await p.close();
  }

  // ---- T12/T13/T14: other page shapes and awkward ids
  {
    // no headings at all: anchor empty, text carries it
    const html = pageHtml({ noHeads: true });
    const p = await load(ctx, html);
    await scrollTo(p, 2400);
    const ans = await p.evaluate(CAPTURE_VIEW), c = f(ans), want = await sy(p);
    eq('T12 only the page title heading left -> that is the anchor', c.a, 'firstHeading');
    await fresh(p, html);
    eq('T12 exact with only the page title heading', await p.evaluate(restoreScript(ans)), 'exact'); await sleep(30);
    near('T12 position', await sy(p), want, 2);
    // and a page with no heading at all (no h1 either): the anchor is empty and the text alone carries the position
    const bare = html.replace('<h1 id="firstHeading">Page Title</h1>', '');
    await fresh(p, bare); await scrollTo(p, 2400);
    const bans = await p.evaluate(CAPTURE_VIEW), bw = await sy(p);
    eq('T12 no heading at all -> empty anchor', f(bans).a, '');
    await fresh(p, bare);
    eq('T12 exact without any heading', await p.evaluate(restoreScript(bans)), 'exact'); await sleep(30);
    near('T12 position without any heading', await sy(p), bw, 2);
    // legacy markup: id on a span inside the h2, "[edit]" must not leak into the heading text
    const legacy = pageHtml({ legacy: true });
    await fresh(p, legacy);
    await scrollTo(p, 3100);
    const lc = f(await p.evaluate(CAPTURE_VIEW)); const lw = await sy(p);
    check('T13 legacy heading id found', /^Sec_\d+$/.test(lc.a), lc.a);
    check('T13 legacy heading text has no [edit]', /^Section \d+$/.test(lc.h), lc.h);
    const lans = await p.evaluate(CAPTURE_VIEW);
    await fresh(p, legacy);
    eq('T13 legacy exact', await p.evaluate(restoreScript(lans)), 'exact'); await sleep(30);
    near('T13 legacy position', await sy(p), lw, 2);
    // ids with punctuation, unicode, percent, ampersand, equals, plus
    const ids = ['Uranium-235_(U-235)', 'Ürän_235', 'C++_&_Rust=1%25', 'A+B', "Quote's_\"x\"", 'Plain'];
    const idHtml = pageHtml({ sections: ids.length, ids: s => ids[s - 1].replace(/"/g, '&quot;') });
    await fresh(p, idHtml);
    for (let s = 1; s <= ids.length; s++) {
      const y = await p.evaluate(`(function(){var h=document.querySelectorAll('#mw-content-text h2')[${s - 1}];return h.getBoundingClientRect().top+pageYOffset-50+30;})()`);
      await scrollTo(p, y);
      const a = await p.evaluate(CAPTURE_VIEW), cc = f(a), w = await sy(p);
      eq(`T14 id round-trips through capture (${ids[s - 1]})`, cc.a, ids[s - 1]);
      await fresh(p, idHtml);
      eq(`T14 restore with that id exact`, await p.evaluate(restoreScript(a)), 'exact'); await sleep(20);
      near(`T14 position (${ids[s - 1]})`, await sy(p), w, 2);
    }
    await p.close();
  }

  // ---- T15/T16/T17: device scale / zoom independence, #fragment, sidebar never captured
  {
    const html = pageHtml();
    const p = await load(ctx, html);
    await scrollTo(p, 2000);
    const ans = await p.evaluate(CAPTURE_VIEW), want = await sy(p);
    const ctx2 = await browser.newContext({ viewport: { width: 1000, height: 700 }, deviceScaleFactor: 2 });
    const p2 = await load(ctx2, html);
    eq('T15 exact at another device scale', await p2.evaluate(restoreScript(ans)), 'exact'); await sleep(30);
    near('T15 same CSS position at device scale 2', await sy(p2), want, 2);
    await ctx2.close();
    await p.close();
    const p3 = await ctx.newPage();
    await p3.route('https://nucleartech.wiki/**', r => r.fulfill({ status: 200, contentType: 'text/html', body: html }));
    await p3.goto('https://nucleartech.wiki/wiki/Steel_(alloy)?x=1#Sec_5');
    const u = f(await p3.evaluate(CAPTURE_VIEW)).u;
    eq('T16 the #fragment is not part of the saved address', u, 'https://nucleartech.wiki/wiki/Steel_(alloy)?x=1');
    for (const y of [0, 600, 3000]) {
      await scrollTo(p3, y);
      const t = f(await p3.evaluate(CAPTURE_VIEW)).t;
      check(`T17 sidebar/header text never captured (y=${y})`, !/^(Toc item|Personal item|Contents|Header)/.test(t), t);
    }
    await p3.close();
  }

  // ---- T19: hostile / empty pages do not throw (the wrapper turns a failure into an empty answer)
  {
    const p = await ctx.newPage();
    await p.goto('about:blank');
    const a = await p.evaluate(CAPTURE_VIEW);
    check('T19 about:blank capture does not throw', typeof a === 'string', a);
    const q = await p.evaluate(restoreScript('a=Missing&t=none&so=5&bo=0&r=0.4&y=300'));
    check('T19 about:blank restore does not throw', typeof q === 'string', q);
    await p.close();
  }

  await browser.close();
  console.log(`${checks} checks, ${failures} failures`);
  process.exit(failures ? 1 : 0);
})().catch(e => { console.error(e); process.exit(2); });

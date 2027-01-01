// Screens and actions. All data comes through store (store.js).
import { BN, ONE, BN_HEADS } from './bn.js';
import { bookCover, kindBook, stack } from './covers.js';
import { makePanel } from './panel.js';
import { makeVisitor } from './visitor.js';

export function startApp(store, { baseUrl, live }) {
  // Text in the code is English; bn.js holds the Bangla version. "|2" only tells apart two uses of the same word.
  let lang = 'bn';
  try { if (localStorage.libraryLang === 'en') lang = 'en'; } catch {}
  const t = (s, n) => lang === 'bn' ? BN[s] ?? s : (n === 1 && ONE[s]) || s.split('|')[0];
  const langBtn = () => `<button class="btn round" data-do="look" aria-label="${t('Appearance')}" title="${t('Appearance')}">${icon('look')}</button><button class="btn" data-do="lang" lang="${lang === 'en' ? 'bn' : 'en'}">${lang === 'en' ? BN.language : 'English'}</button>`;
  const root = document.querySelector('#app');
  const esc = v => String(v ?? '').replace(/[&<>"']/g, c => `&#${c.charCodeAt(0)};`);
  const loc = () => lang === 'en' ? 'en-GB' : 'bn-BD';
  const num = n => Number(n).toLocaleString(loc());
  const pad = n => String(n).padStart(2, '0');
  const iso = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  const today = () => iso(new Date());
  const day = s => s ? new Date(s + 'T00:00').toLocaleDateString(loc(), { day: 'numeric', month: 'long', year: 'numeric' }) : '';
  const since = s => lang === 'bn' ? day(s) + BN.since : 'since ' + day(s);
  const same = s => String(s || '').normalize('NFC').toLowerCase().replace(/\s+/g, ' ').trim();
  const key = b => same(b.title) + '|' + same(b.author);
  let STATUS, NOSHELF;
  const words = () => { STATUS = { Unread: t('Unread'), 'Want to read': t('Want to read'), Reading: t('Reading'), 'On hold': t('On hold'), Read: t('Read'), Abandoned: t('Abandoned') }; NOSHELF = t('No shelf set'); };
  words();
  // Before the database upgrade only three states exist
  const statuses = () => Object.entries(STATUS).filter(([k]) => x || ['Unread', 'Reading', 'Read'].includes(k));
  const late = b => b.is_borrowed && b.due_on && b.due_on < today();

  let me = null, books = [], x = null, visiting = false, tab = 'home', view = 'shelf', group = 'shelf_location', sort = 'code', q = '', cat = '', status = '', skip = new Set(), stream = null;
  const owner = () => me?.role === 'owner';
  const title = () => { document.documentElement.lang = lang; if (live) document.title = t('My Library'); };
  title();
  const $ = s => document.querySelector(s);

  document.body.insertAdjacentHTML('beforeend', '<dialog id="dlg" aria-labelledby="dtitle"></dialog><div id="toast" role="status"></div>');
  const dlg = $('#dlg');
  let toastTimer, stepBack = false;
  const toast = t => { $('#toast').textContent = t; clearTimeout(toastTimer); toastTimer = setTimeout(() => $('#toast').textContent = '', 3500); };
  function problem(e) {
    const m = String(e?.message || e);
    if (/fetch|network|load failed/i.test(m)) return t('Can’t reach the database. Check your internet and try again shortly.');
    if (/invalid login/i.test(m)) return t('Wrong email or password.');
    if (/NO_SUCH_USER/.test(m)) return t('No account has this email. Create the user in Supabase first.');
    if (/library_members|schema cache|does not exist/i.test(m)) return t('The database setup has not been run yet (setup/database.sql).');
    if (/violates|constraint/i.test(m)) return t('Those numbers don’t fit together. Check them and try again.');
    return t('That didn’t work: ') + m;
  }

  /* ---------- Dialog ---------- */
  function stopCam() { stream?.getTracks().forEach(t => t.stop()); stream = null; }
  function openDlg(title, html) {
    stopCam();
    dlg.innerHTML = `<div class="dhead"><h2 id="dtitle">${esc(title)}</h2><button class="x" data-do="close" aria-label="${t('Close')}">×</button></div>${html}`;
    if (!dlg.open) { dlg.showModal(); if (live) history.pushState({ dlg: 1 }, ''); }
    dlg.scrollTop = 0;
  }
  dlg.addEventListener('close', () => {
    stopCam(); dlg.innerHTML = '';
    if (live && history.state?.dlg) { stepBack = true; history.back(); }
  });
  // The phone back button closes the dialog, or goes back to the page before
  addEventListener('popstate', () => {
    if (stepBack) { stepBack = false; return; }
    if (dlg.open) return dlg.close();
    const at = history.state?.tab || '';
    if (visitor.ready() && (!me || at.startsWith('p-'))) { visiting = true; return visitor.go(at.startsWith('p-') ? at.slice(2) : 'home'); }
    if (me?.role) { tab = at || first(); draw(); }
  });
  const mark = k => { if (live && history.state?.tab !== k) history.pushState({ tab: k }, ''); };

  /* ---------- Small parts ---------- */
  const ICON = {
    books: '<path d="M4 5h6a2 2 0 0 1 2 2v13a2 2 0 0 0-2-2H4zM20 5h-6a2 2 0 0 0-2 2v13a2 2 0 0 1 2-2h6z"/>',
    loans: '<path d="M4 8h14l-4-4M20 16H6l4 4"/>',
    labels: '<path d="M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h2v2h-2zM18 18h2v2h-2zM18 14h2M14 18v2"/>',
    family: '<circle cx="9" cy="8" r="3.500"/><path d="M3 20c0-4 2.500-6 6-6s6 2 6 6M16 5a3.500 3.500 0 0 1 0 6.500M18 14.500c2 .8 3 2.700 3 5.500"/>',
    look: '<circle cx="12" cy="12" r="8.500"/><path d="M12 3.500v17a8.500 8.500 0 0 0 0-17z" fill="currentColor"/>',
    home: '<path d="M4 11l8-7 8 7v9h-5v-6H9v6H4z"/>', authors: '<path d="M4 20c1-9 6-15 16-16-1 8-6 12-12 12M4 20l7-8"/>', cats: '<path d="M4 4h7l9 9-7 7-9-9z"/><path d="M8 8h.1"/>',
    shelves: '<path d="M4 20h16M6 20V6h4v14M10 9h4v11M15 20l-1-12 4-1 2 13"/>', files: '<path d="M6 3h8l4 4v14H6zM14 3v4h4M9 13h6M9 17h6"/>', reading: '<circle cx="12" cy="12" r="8.500"/><path d="M12 7v5l3.500 2"/>',
    notes: '<path d="M5 4h14v12l-4 4H5zM15 20v-4h4M8 9h8M8 13h5"/>', reports: '<path d="M5 20v-7M12 20V5M19 20v-10"/>', settings: '<path d="M4 7h9M17 7h3M4 17h3M11 17h9"/><circle cx="15" cy="7" r="2"/><circle cx="9" cy="17" r="2"/>',
    menu: '<path d="M5 7h14M5 12h14M5 17h14"/>', visit: '<circle cx="12" cy="12" r="8.500"/><path d="M3.500 12h17M12 3.500c4.500 5 4.500 12 0 17M12 3.500c-4.500 5-4.500 12 0 17"/>', logout: '<path d="M10 4H5v16h5M14 8l4 4-4 4M18 12H9"/>', find: '<circle cx="11" cy="11" r="6.500"/><path d="M16 16l5 5"/>'
  };
  const icon = k => `<svg class="ic" viewBox="0 0 24 24" aria-hidden="true">${ICON[k]}</svg>`;
  const coverHtml = b => bookCover(b, esc);
  const volume = b => `<button class="vol${b.is_borrowed ? ' out' : ''}" data-book="${esc(b.id)}">${coverHtml(b)}<strong>${esc(b.title)}</strong><small>${esc(b.author || '')}</small>${b.is_borrowed ? `<span class="tagout">${t('On loan')}</span>` : ''}</button>`;
  // On the bookcase: the cover alone, with its serial on the edge of the plank
  const standing = b => `<button class="vol up${b.is_borrowed ? ' out' : ''}" data-book="${esc(b.id)}" title="${esc([b.title, b.author].filter(Boolean).join('\n'))}" aria-label="${esc(b.title + (b.is_borrowed ? ', ' + t('On loan') : ''))}">${coverHtml(b)}${b.is_borrowed ? `<span class="tagout">${t('On loan')}</span>` : ''}<i class="edge">${esc((b.book_code || '').replace(/^\D+/, ''))}</i></button>`;
  const line = b => `<li><button class="item" data-book="${esc(b.id)}">${coverHtml(b)}<span class="what"><strong>${esc(b.title)}</strong><em>${esc(b.author || '')}</em><small>${esc([b.category, b.shelf_location && shelfName(b.shelf_location), b.book_code].filter(Boolean).join(' · '))}</small></span></button>
    ${b.is_borrowed ? `<span class="pill away">${t('On loan')}</span>` : owner() || x ? `<select class="pill ${esc(b.reading_status)}" data-rs="${esc(b.id)}" id="rs-${esc(b.id)}" aria-label="${esc(t('Reading status') + ': ' + b.title)}">${statuses().map(([k, v]) => `<option value="${k}"${k === b.reading_status ? ' selected' : ''}>${v}</option>`).join('')}</select>` : `<span class="pill ${esc(b.reading_status)}">${STATUS[b.reading_status] || ''}</span>`}</li>`;
  const order = () => { const on = view === 'shelf' ? group : sort; return (view === 'shelf' ? [['shelf_location', t('By shelf')], ['author', t('By author')], ['category', t('By category')]] : [['code', t('By number')], ['title', t('By title')], ['author', t('By author')], ['new', t('Newest first')]]).map(([k, v]) => `<option value="${k}"${k === on ? ' selected' : ''}>${v}</option>`).join(''); };
  const count = k => books.filter(b => k === 'out' ? b.is_borrowed : b.reading_status === k).length;
  // The serial number keeps the QR small and easy to scan
  const qrUrl = b => baseUrl + (b.book_code ? '?b=' + encodeURIComponent(b.book_code) : '?id=' + encodeURIComponent(b.id));
  const bySerial = (a, b) => String(a.book_code).localeCompare(String(b.book_code), 'en', { numeric: true });
  const qrSvg = b => { const c = qrcode(0, 'M'); c.addData(qrUrl(b)); c.make(); return c.createSvgTag({ cellSize: 4, margin: 8, scalable: true }); };
  const uniq = f => [...new Set(books.map(b => b[f]).filter(Boolean))].sort((a, b) => a.localeCompare(b, 'bn', { numeric: true }));
  // A shelf written as a bare number reads better with its word: "Shelf 2"
  const shelfName = v => /^[0-9০-৯]+$/.test(v) ? `${t('Shelf')} ${v}` : v;
  const byText = f => (a, b) => (!a[f] - !b[f]) || String(a[f] || '').localeCompare(String(b[f] || ''), 'bn', { numeric: true }) || bySerial(a, b);
  const SORTS = { code: bySerial, title: byText('title'), author: byText('author'), new: (a, b) => -bySerial(a, b) };
  const found = () => books.filter(b => (!cat || b.category === cat) && (!status || (status === 'out' ? b.is_borrowed : b.reading_status === status)) &&
    (!q || [b.title, b.author, b.isbn, b.publisher, b.category, b.book_code, b.shelf_location].some(v => same(v).includes(same(q))))).sort(view === 'shelf' ? bySerial : SORTS[sort]);

  const shared = { store, live, root, dlg, t, num, esc, day, today, iso, same, key, loc, icon, coverHtml, kindBook, stack, volume, shelfName, bySerial, uniq, toast, problem, openDlg, langBtn, statuses, owner, mark: k => mark(k),
    get books() { return books; }, get x() { return x; }, own: m => own(m), tabs: () => tabs(), draw: () => draw(), showBook: (id, stay) => showBook(id, stay), reload: async () => { await load(); draw(); },
    put: b => { books = books.map(z => z.id === b.id ? b : z); }, putMany: l => { const m = new Map(l.map(b => [b.id, b])); books = books.map(b => m.get(b.id) || b); },
    search: text => { q = text; cat = status = ''; tab = 'books'; mark(tab); draw(); scrollTo(0, 0); } };
  const panel = makePanel(shared), visitor = makeVisitor(shared);

  /* ---------- Pages ---------- */
  function results() {
    const list = found();
    if (!books.length) return `<div class="none">${stack()}<h2>${t('The shelves are empty')}</h2><p class="soft">${owner() ? t('Add your first book, or bring in a whole list from Excel.') : t('Books will appear here once they are added.')}</p>${owner() ? `<div class="row" style="justify-content:center"><button class="btn main" data-do="new">${t('Add book')}</button><button class="btn" data-do="bulk">${t('Add many')}</button></div>` : ''}</div>`;
    if (!list.length) return `<div class="none"><h2>${t('No matching books')}</h2><p class="soft">${t('Try another spelling, or clear the filters.')}</p><button class="btn" data-do="clear">${t('Show all books')}</button></div>`;
    if (view === 'list') return `<ul class="list books">${list.map(line).join('')}</ul>`;
    if (view === 'grid') return `<div class="covers">${list.map(volume).join('')}</div>`;
    const groups = new Map();
    for (const b of list) { const k = b[group] || ''; groups.has(k) ? groups.get(k).push(b) : groups.set(k, [b]); }
    const names = [...groups.keys()].sort((a, b) => (!a - !b) || a.localeCompare(b, 'bn', { numeric: true }));
    const label = n => n ? (group === 'shelf_location' ? shelfName(n) : n) : { shelf_location: NOSHELF, author: t('No author'), category: t('No category') }[group];
    const rows = names.map(n => `<section class="shelf"><h2>${esc(label(n))} <small>${num(groups.get(n).length)}${t(' books', groups.get(n).length)}</small></h2><div class="case">${groups.get(n).map(standing).join('')}</div></section>`);
    if (!q && !cat && !status) rows.splice(1, 0, banner());
    return rows.join('');
  }
  function banner() {
    const read = count('Read'), card = (k, label) => `<button data-st="${k}"><b>${num(count(k))}</b><span>${label}</span></button>`;
    return `<section class="banner">${stack()}<div><h2>${t('{a} of {b} read').replace('{a}', num(read)).replace('{b}', num(books.length))}</h2><div class="bar"><i style="width:${read / books.length * 100}%"></i></div><button class="btn main" data-do="pick">${t('Pick a book for me')}</button></div><div class="cards">${card('Unread', t('Still to read'))}${card('Reading', t('Reading now'))}${card('out', t('Out on loan'))}</div></section>`;
  }
  const kinds = () => { const c = uniq('category'); return c.length ? [null, ...c].map((k, i) => `<button data-cat="${esc(k ?? '')}" aria-pressed="${(k ?? '') === cat}">${kindBook(k, i)}<span>${k === null ? t('All') : esc(k)}</span></button>`).join('') : ''; };
  const drawResults = () => { const r = $('#results'); if (r) r.innerHTML = results(); };

  const pages = {
    books: () => `<div class="find"><label class="search">${icon('find')}<input id="q" type="search" placeholder="${t('Search by title, author, shelf or number')}" aria-label="${t('Search books')}" value="${esc(q)}"></label>
      ${owner() ? `<button class="btn main" data-do="new">${t('Add book')}</button><button class="btn" data-do="bulk">${t('Add many')}</button>` : ''}</div>
      <div class="kinds" aria-label="${t('Category')}">${kinds()}</div>
      <div class="row apart sum"><h1>${num(books.length)}${t(' books', books.length)}</h1><div class="row"><select id="status" aria-label="${t('Status')}"><option value="">${t('Any status')}</option>${[...statuses(), ['out', t('On loan')]].map(([k, v]) => `<option value="${k}"${k === status ? ' selected' : ''}>${v}</option>`).join('')}</select>
      <select id="order" aria-label="${t('Arrange')}">${order()}</select><div class="view"><button data-view="shelf" aria-pressed="${view === 'shelf'}">${t('Shelf')}</button><button data-view="grid" aria-pressed="${view === 'grid'}">${t('Covers')}</button><button data-view="list" aria-pressed="${view === 'list'}">${t('List')}</button></div></div></div>
      <div id="results">${results()}</div>`,
    ...panel.pages,
    loans: () => {
      const out = books.filter(b => b.is_borrowed).sort((a, b) => (a.due_on || '9999').localeCompare(b.due_on || '9999'));
      return `<div class="wrap"><h1>${t('On loan: ')}${num(out.length)}${t(' books', out.length)}</h1><p class="soft" style="margin-bottom:18px">${t('To lend a book, open it and press "Lend".')}</p>${out.length ? `<ul class="list">${out.map(b => `<li class="row apart" style="padding:12px 0"><div><strong>${esc(b.title)}</strong><p class="small">${esc(b.borrowed_by || t('No name recorded'))}${b.borrowed_on ? `, <span class="soft">${since(b.borrowed_on)}</span>` : ''}</p>${b.due_on ? `<p class="small ${late(b) ? 'warn' : 'soft'}">${late(b) ? t('Overdue since ') : t('Due: ')}${day(b.due_on)}</p>` : ''}</div><button class="btn" data-back="${esc(b.id)}">${t('Returned')}</button></li>`).join('')}</ul>` : `<div class="none"><h2>${t('Every book is home')}</h2></div>`}${panel.history()}</div>`;
    },
    labels: () => {
      const list = [...books].sort(bySerial);
      return `<div class="wrap"><div class="noprint"><div class="row apart"><div><h1>${t('QR labels')}</h1><p class="soft">${t('Five to a row on A4. Cut them out and stick one inside each cover.')}</p></div><button class="btn main" data-do="print"><span id="lcount"></span></button></div><div class="row" style="margin-top:14px"><button class="btn" data-do="all">${t('Select all')}</button><button class="btn" data-do="nil">${t('Select none')}</button></div></div>
      <div class="tags">${list.map(b => `<label class="tag"><input type="checkbox" data-tag="${esc(b.id)}"${skip.has(b.id) ? '' : ' checked'} aria-label="${esc(b.title)}">${qrSvg(b)}<b>${esc(b.title)}</b><i>${esc([b.book_code, b.shelf_location].filter(Boolean).join(' · '))}</i></label>`).join('')}</div></div>`;
    },
    family: () => `<div class="wrap" style="max-width:720px"><h1>${t('Users')}</h1><p class="soft" style="margin:4px 0 18px">${t('Family members can search and view books. Only you see prices, your notes and who has borrowed a book.')}</p><ul class="list" id="mlist"><li style="padding:14px 0" class="soft">${t('Loading…')}</li></ul>
      <form id="mform" class="box"><h3 style="margin-bottom:10px">${t('New member')}</h3><div class="grid"><label><span>${t('Name')}</span><input id="mname" name="name" required></label><label><span>${t('Email')}</span><input id="mmail" name="email" type="email" required></label></div><p class="small soft" style="margin:10px 0">${t('First create their email and password in Supabase under Authentication &gt; Users &gt; Add user.')}</p><button class="btn main">${t('Add')}</button><p class="warn small" id="merr"></p></form></div>`
  };

  const first = () => owner() ? 'home' : 'books';
  // On a phone only the main ones stay in the bar; the rest are under Menu
  const tabs = () => (owner() ? [['home', t('Overview'), 1], ['books', t('Books'), 1], ['authors', t('Authors')], ['cats', t('Categories and publishers')], ['shelves', t('Copies and shelves')], ['labels', t('QR labels')], ['files', t('Digital files')], ['reading', t('Reading|2'), 1], ['notes', t('Notes and reviews')], ['loans', t('Loans'), 1], ['reports', t('Reports')], ['family', t('Users')], ['settings', t('Settings and backup')], ['menu', t('Menu'), 2]]
    : x ? [['books', t('Books'), 1], ['reading', t('Reading|2'), 1]] : []).map(([id, label, bar]) => ({ id, label, bar }));
  function draw() {
    visiting = false; title();
    if (!tabs().some(k => k.id === tab)) tab = first();
    const out = books.filter(b => b.is_borrowed).sort((a, b) => (a.due_on || '9999').localeCompare(b.due_on || '9999'));
    const aside = owner() && tab === 'books' && out.length ? `<aside class="panel"><h2>${t('Out on loan')}</h2>${out.map(b => `<div class="lent"><button class="mini" data-book="${esc(b.id)}" aria-label="${esc(b.title)}">${coverHtml(b)}</button><div><strong>${esc(b.title)}</strong><p>${esc(b.borrowed_by || t('No name recorded'))}</p>${b.due_on ? `<p class="${late(b) ? 'warn' : 'soft'}">${late(b) ? t('Overdue since ') : t('Due: ')}${day(b.due_on)}</p>` : ''}<button class="btn" data-back="${esc(b.id)}">${t('Returned')}</button></div></div>`).join('')}</aside>` : '';
    root.innerHTML = `<div class="app${owner() ? ' wide' : ''}${aside ? ' three' : ''}"><header class="side"><b class="logo">${t('My Library')}</b>${tabs().length ? `<nav style="--n:${tabs().filter(k => k.bar).length}" aria-label="${t('Menu')}">${tabs().map(k => `<button data-tab="${k.id}" class="${k.bar === 2 ? 'only' : k.bar ? '' : 'rest'}"${k.id === tab || (k.id === 'menu' && !tabs().find(z => z.id === tab)?.bar) ? ' aria-current="page"' : ''}><span class="dot">${icon(k.id)}</span><span>${k.label}</span></button>`).join('')}</nav>` : ''}<div class="acts">${langBtn()}${owner() ? `<button class="btn rest" data-do="visit">${t('View public site')}</button>` : ''}<button class="btn" data-do="logout">${t('Log out')}</button></div></header><main>${pages[tab]()}</main>${aside}</div>`;
    if (tab === 'labels') countTags();
    if (tab === 'family') drawMembers();
    panel.after(tab);
  }
  function countTags() { const n = books.filter(b => !skip.has(b.id)).length; $('#lcount').textContent = `${num(n)}${t(' labels to print', n)}`; $('[data-do=print]').disabled = !n; }
  async function drawMembers() {
    try {
      const list = await store.members();
      if ($('#mlist')) $('#mlist').innerHTML = list.map(m => `<li class="row apart" style="padding:12px 0"><div><strong>${esc(m.name || m.email)}</strong><p class="small soft">${esc(m.email)}</p></div>${m.role === 'owner' ? `<span class="soft">${t('Owner')}</span>` : `<button class="btn bad" data-drop="${esc(m.user_id)}">${t('Remove')}</button>`}</li>`).join('');
    } catch (e) { if ($('#mlist')) $('#mlist').innerHTML = `<li class="warn" style="padding:14px 0">${esc(problem(e))}</li>`; }
  }

  /* ---------- One book ---------- */
  function showBook(id, stay) {
    const b = books.find(x => x.id === id);
    if (!b) return toast(t('That book could not be found.'));
    const rows = [[t('Author'), b.author], [t('Location'), b.is_borrowed ? t('On loan|2') : b.shelf_location ? shelfName(b.shelf_location) : NOSHELF], [t('Category'), b.category], [t('Status'), x ? '' : STATUS[b.reading_status]], [t('Publisher'), b.publisher], [t('Year'), b.publication_year && Number(b.publication_year).toLocaleString(loc(), { useGrouping: false })], [t('Language'), b.language && t(b.language)], [t('Pages'), b.total_pages && num(b.total_pages)], [t('Condition'), b.condition && t(b.condition)], ['ISBN', b.isbn], [t('Number'), b.book_code],
      ...(owner() ? [[t('Bought'), day(b.purchase_date)], [t('Price'), b.purchase_price != null && b.purchase_price !== '' ? num(b.purchase_price) + t(' BDT') : ''], [t('Notes'), b.notes]] : [])].filter(r => r[1]);
    const at = stay ? dlg.scrollTop : 0;
    openDlg(b.title, `<div class="book"><div>${coverHtml(b)}</div><div><dl style="margin-top:0">${rows.map(([k, v]) => `<dt>${k}</dt><dd>${esc(v)}</dd>`).join('')}</dl></div><div class="rest" style="grid-column:1/-1">${b.description ? `<p style="white-space:pre-line;margin-bottom:14px">${esc(b.description)}</p>` : ''}
      ${!owner() ? '' : b.is_borrowed ? `<div class="box row apart" style="margin-top:0"><div><strong>${esc(b.borrowed_by || t('Someone'))}${t(' has this book')}</strong><p class="small ${late(b) ? 'warn' : 'soft'}">${[b.borrowed_on && since(b.borrowed_on), b.due_on && t('due ') + day(b.due_on)].filter(Boolean).join(', ')}</p></div><button class="btn main" data-back="${esc(b.id)}">${t('Returned')}</button></div>`
        : `<details class="box" style="margin-top:0;padding-block:6px"><summary>${t('Lend')}</summary><form id="lend" data-id="${esc(b.id)}" class="grid" style="padding-bottom:10px"><label class="all"><span>${t('Lent to')}</span><input id="lwho" name="who" required></label><label><span>${t('Lent on')}</span><input id="lon" name="on" type="date" value="${today()}" required></label><label><span>${t('Due back (optional)')}</span><input id="ldue" name="due" type="date"></label><button class="btn main all">${t('Save loan')}</button></form></details>`}
      ${panel.extra(b)}
      <div class="box row" style="flex-wrap:nowrap"><div class="qr">${qrSvg(b)}</div><p class="small">${t('Scan with a phone camera to open this book. You need to be logged in.')}</p></div>
      ${owner() ? `<div class="row" style="margin-top:16px"><button class="btn main" data-edit="${esc(b.id)}">${t('Edit')}</button><button class="btn bad" data-del="${esc(b.id)}">${t('Delete')}</button></div>` : ''}</div></div>`);
    dlg.scrollTop = at;
  }

  /* ---------- Add and edit ---------- */
  // The cover beside the photo buttons: the new photo, the saved one, or the drawn cover
  let shotUrl = '';
  const photoHtml = b => coverHtml({ ...b, title: b.title || t('Title') });
  function drawPhoto() {
    const el = $('#bform'), file = $('#f_cover').files[0], old = books.find(b => b.id === el.dataset.id);
    URL.revokeObjectURL(shotUrl); shotUrl = file ? URL.createObjectURL(file) : '';
    const url = shotUrl || el.dataset.found || (el.dataset.nophoto ? '' : old?.cover_url || '');
    $('#shot').innerHTML = photoHtml({ book_code: old?.book_code, title: $('#f_title').value, author: $('#f_author').value, category: $('#f_category').value, cover_url: url });
    $('#unphoto').hidden = !url;
  }
  function choosePhoto(camera) { const i = $('#f_cover'); camera ? i.setAttribute('capture', 'environment') : i.removeAttribute('capture'); i.click(); }
  function form(b = {}, note = '') {
    const f = (n, l, x = '') => `<label><span>${l}</span><input id="f_${n}" name="${n}" value="${esc(b[n])}" ${x}></label>`;
    const camera = live && 'BarcodeDetector' in window && navigator.mediaDevices;
    openDlg(b.id ? t('Edit') : t('Add book'), `<p class="small" id="fnote" role="status">${esc(note)}</p><form id="bform" data-id="${esc(b.id || '')}">
      <div class="box photo"><div id="shot">${photoHtml(b)}</div><div><h3>${t('Cover photo')}</h3><p class="small soft">${t('Optional. Without one, the app draws a cover.')}</p><div class="row"><button type="button" class="btn main" data-do="snap">${t('Take photo')}</button><button type="button" class="btn" data-do="gallery">${t('From gallery')}</button><button type="button" class="btn" data-do="finder">${t('Find real cover')}</button><button type="button" class="btn bad" data-do="unphoto" id="unphoto"${b.cover_url ? '' : ' hidden'}>${t('Remove photo')}</button></div></div><input id="f_cover" name="cover" type="file" accept="image/*" hidden>
      <div id="finder" hidden><div class="row" style="flex-wrap:nowrap"><input id="f_find" type="search" aria-label="${t('Find real cover')}" placeholder="Aranyak Bibhutibhushan"><button type="button" class="btn" data-do="findCovers">${t('Find')}</button></div><p class="small soft" id="findmsg" role="status">${t('Write a Bangla name in English letters, such as Aranyak.')}</p><div id="finds"></div></div></div>
      ${b.id ? '' : `<div class="box" style="margin:0 0 16px"><label><span>${t('Have an ISBN? Enter it first and we may find the title')}</span></label><div class="row" style="flex-wrap:nowrap"><input id="f_isbn" name="isbn" inputmode="numeric" aria-label="ISBN" value="${esc(b.isbn)}">${camera ? `<button type="button" class="btn" data-do="scan">${t('Scan')}</button>` : ''}<button type="button" class="btn" data-do="lookup">${t('Find')}</button></div><div id="cam"></div><p class="small soft" id="isbnmsg" role="status">${t('Bangla books are often not listed. If so, fill in the details below.')}</p></div>`}
      <div class="grid"><label class="all"><span>${t('Title')}</span><input id="f_title" name="title" required value="${esc(b.title)}"></label>${f('author', t('Author'), 'list="l_author"')}${f('category', t('Category'), 'list="l_category"')}${f('shelf_location', t('Shelf|2'), `list="l_shelf_location" placeholder="${t('e.g. Shelf 1')}"`)}
      <label><span>${t('Reading status')}</span><select id="f_reading_status" name="reading_status">${statuses().map(([k, v]) => `<option value="${k}"${k === (b.reading_status || 'Unread') ? ' selected' : ''}>${v}</option>`).join('')}</select></label></div>
      <details${b.id ? ' open' : ''}><summary>${t('More details')}</summary><div class="grid">${b.id ? f('isbn', 'ISBN', 'inputmode="numeric"') : ''}${f('publisher', t('Publisher'), 'list="l_publisher"')}${f('publication_year', t('Year'), 'type="number" min="1000" max="2100"')}${f('language', t('Language'), 'list="l_language"')}${f('purchase_date', t('Date bought'), 'type="date"')}${f('purchase_price', t('Price (BDT)'), 'type="number" min="0" step="any"')}${x ? `${f('total_pages', t('Pages'), 'type="number" min="1"')}<label><span>${t('Condition')}</span><select id="f_condition" name="condition"><option value=""></option>${['Good', 'Worn', 'Damaged', 'Lost'].map(k => `<option value="${k}"${k === b.condition ? ' selected' : ''}>${t(k)}</option>`).join('')}</select></label><label class="all"><span>${t('About this book')}</span><textarea id="f_description" name="description" rows="3">${esc(b.description)}</textarea></label>` : ''}<label class="all"><span>${t('Notes')}</span><textarea id="f_notes" name="notes" rows="3">${esc(b.notes)}</textarea></label></div></details>
      ${['author', 'category', 'shelf_location', 'publisher', 'language'].map(k => `<datalist id="l_${k}">${uniq(k).map(v => `<option value="${esc(v)}">`).join('')}</datalist>`).join('')}
      <p class="warn small" id="ferr" role="alert"></p><div class="row" style="margin-top:14px"><button class="btn main" value="done">${t('Save')}</button>${b.id ? '' : `<button class="btn" value="next">${t('Save and add next')}</button>`}</div></form>`);
    $(b.id || !camera ? '#f_title' : '#f_isbn').focus({ preventScroll: true });
  }
  async function shrink(file) {
    const img = await createImageBitmap(file), k = Math.min(1, 480 / img.width), c = document.createElement('canvas');
    c.width = img.width * k; c.height = img.height * k; c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
    return new Promise((y, n) => c.toBlob(x => x ? y(x) : n(new Error(t('The photo could not be read'))), 'image/jpeg', .82));
  }
  let twice = '';
  async function saveForm(el, next) {
    const d = Object.fromEntries(new FormData(el)), file = d.cover, id = el.dataset.id; delete d.cover;
    for (const k in d) d[k] = d[k].normalize?.('NFC').trim() || null;
    if (!file?.size && el.dataset.found) d.cover_url = el.dataset.found;
    else if (!file?.size && el.dataset.nophoto) d.cover_url = null;
    if (d.isbn) d.isbn = d.isbn.replace(/[\s-]/g, '');
    if (!d.title) return $('#ferr').textContent = t('Enter a title.');
    if (!id && twice !== key(d) && books.some(b => key(b) === key(d))) { twice = key(d); return $('#ferr').textContent = t('You already have this book. If it is another copy, press Save again.'); }
    for (const k of ['publication_year', 'purchase_price', 'total_pages']) if (d[k] != null) d[k] = Number(d[k]);
    const btns = el.querySelectorAll('button'); btns.forEach(b => b.disabled = true);
    try {
      let saved = await store.save(id ? { id, ...d } : d), coverFail = false;
      books = id ? books.map(b => b.id === id ? saved : b) : [saved, ...books];
      if (file?.size) try { saved = await store.save({ id: saved.id, cover_url: await store.uploadCover(saved.id, await shrink(file)) }); books = books.map(b => b.id === saved.id ? saved : b); } catch { coverFail = true; }
      twice = ''; draw();
      const done = `"${saved.title}"${t(' saved.')}` + (coverFail ? t(' The photo did not upload.') : '');
      if (next) form({ category: saved.category, shelf_location: saved.shelf_location, language: saved.language }, done); else { dlg.close(); toast(done); }
    } catch (e) { $('#ferr').textContent = problem(e); btns.forEach(b => b.disabled = false); }
  }

  /* ---------- ISBN ---------- */
  const getJson = u => fetch(u, { signal: AbortSignal.timeout(10000) }).then(r => r.ok ? r.json() : null).catch(() => null);
  // Real covers by title, from Open Library. Bangla books are mostly listed there in English letters.
  function finder() {
    const box = $('#finder'); box.hidden = !box.hidden;
    if (!box.hidden) { const i = $('#f_find'); if (!i.value) i.value = [$('#f_title').value, $('#f_author').value].join(' ').trim(); i.focus(); if (i.value) findCovers(); }
  }
  async function findCovers() {
    const text = $('#f_find').value.trim(), say = m => { if ($('#findmsg')) $('#findmsg').textContent = m; };
    if (!text) return;
    if (!live) return say(t('Online lookup is off in this demo. It works on the real site.'));
    say(t('Searching…')); $('#finds').innerHTML = '';
    const res = await getJson(`https://openlibrary.org/search.json?q=${encodeURIComponent(text)}&limit=40&fields=title,author_name,cover_i`);
    if ($('#f_find')?.value.trim() !== text) return;
    if (!res) return say(t('Can’t reach the cover library. Try again shortly.'));
    const hits = (res.docs || []).filter(x => Number.isInteger(x.cover_i) && x.cover_i > 0).slice(0, 12);
    say(hits.length ? t('Tap the cover that matches your book.') : t('No cover found. Try fewer words, or write a Bangla name in English letters, such as Aranyak.'));
    $('#finds').innerHTML = hits.map(x => `<button type="button" data-cover="${x.cover_i}"><img src="https://covers.openlibrary.org/b/id/${x.cover_i}-M.jpg" alt=""><span>${esc(x.title)}</span></button>`).join('');
  }
  async function lookup() {
    const isbn = $('#f_isbn').value.replace(/[\s-]/g, ''), say = t => { if ($('#isbnmsg')) $('#isbnmsg').textContent = t; };
    if (!/^(\d{13}|\d{9}[\dXx])$/.test(isbn)) return say(t('An ISBN has 10 or 13 digits.'));
    if (!live) return say(t('Online lookup is off in this demo. It works on the real site.'));
    say(t('Searching…'));
    const a = (await getJson(`https://openlibrary.org/api/books?bibkeys=ISBN:${isbn}&jscmd=data&format=json`))?.['ISBN:' + isbn];
    if ($('#f_isbn')?.value.replace(/[\s-]/g, '') !== isbn) return;
    const got = { title: a?.title, author: a?.authors?.map(x => x.name).join(', '), publisher: a?.publishers?.[0]?.name, publication_year: (a?.publish_date || '').match(/\d{4}/)?.[0] };
    if (!got.title) return say(t('Nothing found for this ISBN. Enter the title below.'));
    for (const k in got) if (got[k] && !$('#f_' + k).value) $('#f_' + k).value = got[k];
    // Use the real cover from the web unless a photo was already taken
    const art = (a.cover?.large || a.cover?.medium || '').replace(/^http:/, 'https:');
    if (art && !$('#f_cover').files.length) $('#bform').dataset.found = art;
    drawPhoto();
    say(art ? t('Found, with its real cover. Check the details, then save.') : t('Found. Check the details, then save.'));
  }
  async function scan() {
    try {
      stopCam();
      const s = stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
      if (!$('#cam')) return stopCam();
      $('#cam').innerHTML = '<video autoplay playsinline muted style="margin-top:10px"></video>';
      const vid = $('#cam video'), eye = new BarcodeDetector({ formats: ['ean_13'] }); vid.srcObject = s;
      while (stream === s && vid.isConnected) {
        const hit = vid.readyState > 1 && (await eye.detect(vid)).find(x => /^97[89]/.test(x.rawValue));
        if (hit && vid.isConnected) { $('#f_isbn').value = hit.rawValue; stopCam(); $('#cam').innerHTML = ''; return lookup(); }
        await new Promise(r => setTimeout(r, 200));
      }
    } catch { stopCam(); if ($('#isbnmsg')) $('#isbnmsg').textContent = t('The camera could not be opened. Type the number instead.'); }
  }

  /* ---------- Add many ---------- */
  const COLS = [['title', 'Name'], ['author', 'Author'], ['category', 'Category'], ['shelf_location', 'Shelf'], ['publisher', 'Publisher'], ['purchase_date', 'Date bought'], ['purchase_price', 'Price'], ['isbn', 'ISBN'], ['publication_year', 'Year'], ['total_pages', 'Pages'], ['book_code', 'Number']];
  const HEADS = { title: ['title', 'book', 'book name', 'name'], author: ['author', 'writer'], category: ['category', 'genre'], shelf_location: ['shelf', 'location'], publisher: ['publisher'], purchase_date: ['date bought', 'purchase date'], purchase_price: ['price'], isbn: ['isbn'], publication_year: ['year', 'publication year'], total_pages: ['pages', 'number of pages'], book_code: ['number', 'book number'] };
  // Accepts 2026-01-15, 15/01/2026 and Bangla digits
  const plainDigits = v => String(v || '').replace(/[০-৯]/g, d => '০১২৩৪৫৬৭৮৯'.indexOf(d));
  const readDate = v => { const m = plainDigits(v).match(/^(\d{4})-(\d{1,2})-(\d{1,2})$/), n = plainDigits(v).match(/^(\d{1,2})[/.-](\d{1,2})[/.-](\d{4})$/), d = m ? [m[1], m[2], m[3]] : n ? [n[3], n[2], n[1]] : null; if (!d) return null; const x = d.map((p, i) => p.padStart(i ? 2 : 4, '0')).join('-'), at = new Date(x + 'T00:00:00Z'); return !isNaN(at) && at.toISOString().startsWith(x) ? x : null; };
  const readPrice = v => { const x = plainDigits(v).replace(/[^\d.]/g, ''); return x && isFinite(x) ? Number(x) : null; };
  function parse(text) {
    const lines = text.replace(/\r/g, '').split('\n').filter(l => l.trim());
    if (!lines.length) return [];
    const tabbed = lines.some(l => l.includes('\t'));
    const cells = lines.map(l => (tabbed ? l.split('\t') : [...l.matchAll(/(?:^|,)(?:\s*"((?:[^"]|"")*)"\s*|([^,]*))/g)].map(m => m[1] !== undefined ? m[1].replace(/""/g, '"') : m[2])).map(c => c.trim().replace(/^"(.*)"$/, '$1').trim()));
    let order = COLS.map(c => c[0]);
    const head = cells[0].map(c => COLS.find(x => [x[0], ...HEADS[x[0]], ...BN_HEADS[x[0]]].some(h => same(h) === same(c)))?.[0]);
    if (head.includes('title') || head.includes('book_code')) { order = head; cells.shift(); }
    // Same title and author, but a different ISBN means another edition, so that is a new book
    const core = b => { const d = String(b.isbn || '').replace(/[\s-]/g, ''); return d.length === 13 ? d.slice(3, 12) : d.slice(0, 9); };
    const sameBook = (a, b) => key(a) === key(b) && !(core(a) && core(b) && core(a) !== core(b));
    const seen = [], filled = new Set();
    return cells.map(c => { const r = {}; order.forEach((k, i) => { if (k) r[k] = c[i]?.normalize('NFC') || null; }); r.purchase_date = readDate(r.purchase_date); r.purchase_price = readPrice(r.purchase_price); r.publication_year = Number(plainDigits(r.publication_year).match(/^(1[5-9]|20)\d\d$/)?.[0]) || null; r.total_pages = Number(plainDigits(r.total_pages).replace(/\D/g, '')) || null; r.isbn = plainDigits(r.isbn).replace(/[\s-]/g, '').match(/^(\d{13}|\d{9}[\dXx])$/)?.[0] || null; 
      // With a book number the row corrects that very book; cells left empty change nothing
      if (r.book_code) {
        const b = books.find(b => same(b.book_code) === same(plainDigits(r.book_code))); r.dup = true;
        const patch = b && Object.fromEntries(COLS.map(k => k[0]).filter(k => k !== 'book_code' && (k !== 'total_pages' || x) && r[k] != null && String(r[k]) !== String(b[k] ?? '')).map(k => [k, r[k]]));
        if (b && Object.keys(patch).length && !filled.has(b.id)) { r.fill = { id: b.id, ...patch }; r.was = b; filled.add(b.id); }
        return r;
      }
      const mine = r.title ? books.filter(b => sameBook(b, r)) : []; r.dup = !r.title || mine.length > 0 || seen.some(o => sameBook(o, r));
      // A book that is already here only gets its empty boxes filled, never changed
      if (mine.length === 1 && !filled.has(mine[0].id)) {
        const patch = Object.fromEntries(COLS.map(k => k[0]).filter(k => k !== 'title' && k !== 'author' && (k !== 'total_pages' || x) && r[k] != null && (mine[0][k] == null || mine[0][k] === '')).map(k => [k, r[k]]));
        if (Object.keys(patch).length) { r.fill = { id: mine[0].id, ...patch }; filled.add(mine[0].id); }
      }
      seen.push(r); return r; });
  }
  function bulk() {
    openDlg(t('Add many'), `<p>${t('Copy cells from Excel and paste them here, or type one book per line. Column order: title, author, category, shelf, publisher. A title alone is enough.')}</p><form id="bulkform" style="margin-top:12px"><textarea id="paste" rows="7" aria-label="${t('Book list')}" placeholder="${t('The Old Man and the Sea, Ernest Hemingway, Novel, Shelf 2')}"></textarea><div id="peek" style="margin-block:12px"></div><p class="warn small" id="ferr" role="alert"></p><button class="btn main" id="bulkgo" disabled>${t('Add book')}</button></form>`);
  }
  function peek() {
    const rows = parse($('#paste').value), good = rows.filter(r => !r.dup), fix = rows.filter(r => r.was).length, fill = rows.filter(r => r.fill).length - fix, dup = rows.length - good.length - fill - fix, cols = COLS.filter((c, i) => i < 5 || rows.some(r => r[c[0]]));
    $('#bulkgo').disabled = !good.length && !fill && !fix; $('#bulkgo').textContent = good.length ? `${num(good.length)}${t(' books: add now', good.length)}` : fix ? t('Save the corrections') : fill ? t('Fill the empty boxes') : t('Add book');
    $('#peek').innerHTML = rows.length ? `${fix ? `<p class="small soft">${num(fix)}${t(' will be corrected. The old words are crossed out.', fix)}</p>` : ''}${fill ? `<p class="small soft">${num(fill)}${t(' already in the library: only their empty boxes will be filled.', fill)}</p>` : ''}${dup ? `<p class="small soft">${num(dup)}${t(' skipped: already in the library or no title.', dup)}</p>` : ''}<div class="scroll"><table><thead><tr>${cols.map(c => `<th>${t(c[1])}</th>`).join('')}</tr></thead><tbody>${rows.slice(0, 200).map(r => `<tr${r.dup && !r.fill ? ' class="dup"' : ''}>${cols.map(c => `<td>${r.was && c[0] in r.fill && r.was[c[0]] != null && r.was[c[0]] !== '' ? `<s>${esc(r.was[c[0]])}</s> ` : ''}${esc(r[c[0]])}</td>`).join('')}</tr>`).join('')}</tbody></table></div>` : '';
  }

  function csv() {
    const f = ['book_code', 'title', 'author', 'category', 'shelf_location', 'publisher', 'publication_year', 'total_pages', 'language', 'isbn', 'reading_status', 'purchase_date', 'purchase_price', 'is_borrowed', 'borrowed_by', 'borrowed_on', 'due_on', 'notes', 'cover_url'];
    const cell = v => `"${String(v ?? '').replace(/"/g, '""')}"`;
    const a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob(['\ufeff' + [f, ...books.map(b => f.map(k => b[k]))].map(r => r.map(cell).join(',')).join('\r\n')], { type: 'text/csv' }));
    a.download = `library-${today()}.csv`; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 5000);
  }

  /* ---------- Clicks and forms ---------- */
  async function quickStatus(el) {
    const id = el.dataset.rs, old = books.find(b => b.id === id).reading_status; el.disabled = true;
    try { await panel.saveReading(books.find(b => b.id === id), { reading_status: el.value }); if (dlg.open) { draw(); showBook(id, true); } else el.className = 'pill ' + el.value; }
    catch (x) { el.value = old; toast(problem(x)); }
    el.disabled = false;
  }
  // The database writes the loan history, so read it again after a loan or a return
  const loans = async () => { if (x?.loans) try { x.loans = await store.loans(); } catch {} };
  function look() {
    const th = window.libraryTheme, dark = document.documentElement.dataset.mode;
    const modes = { auto: t('Same as device'), light: t('Light'), dark: t('Dark') }, names = { paper: t('Paper'), forest: t('Forest'), ocean: t('Ocean'), rose: t('Rose'), violet: t('Violet'), slate: t('Slate') };
    openDlg(t('Appearance'), `<div class="view full" role="group" aria-label="${t('Light or dark')}">${th.modes.map(m => `<button data-mode-set="${m}" aria-pressed="${m === th.mode}">${modes[m]}</button>`).join('')}</div><h3>${t('Colour')}</h3><div class="swatches">${th.colors.map(k => `<button data-color-set="${k}" aria-pressed="${k === th.color}"><span class="sw" data-mode="${dark}" data-color="${k}"><i></i><i></i><i></i></span>${names[k]}</button>`).join('')}</div><p class="small soft" style="margin-top:16px">${t('Saved on this device only. Everyone can choose their own.')}</p>`);
  }
  const acts = {
    look,
    close: () => dlg.close(), new: () => form({ language: 'Bangla' }), bulk, scan, lookup, finder, findCovers, csv,
    lang: () => { lang = lang === 'en' ? 'bn' : 'en'; try { localStorage.libraryLang = lang; } catch {} words(); title(); visiting ? visitor.draw() : me?.role ? draw() : boot(); },
    clear: () => { q = cat = status = ''; draw(); },
    logout: async () => { await store.logout(); me = null; books = []; x = null; q = cat = status = ''; tab = 'home'; await boot(); },
    login: () => { visiting = false; mark('login'); loginPage(true); }, home: boot, leave: () => draw(),
    visit: async () => { const s = x && await store.publicSite(); if (!s?.is_open) return toast(t('The public site is off. Turn it on in Settings.')); if (dlg.open) dlg.close(); visiting = true; mark('p-home'); visitor.open(s, true); },
    print: () => live ? print() : toast(t('Printing is off in the demo. It works on the real site.')),
    snap: () => choosePhoto(true), gallery: () => choosePhoto(false),
    unphoto: () => { $('#f_cover').value = ''; $('#bform').dataset.nophoto = 1; delete $('#bform').dataset.found; drawPhoto(); },
    pick: () => { const u = books.filter(b => b.reading_status !== 'Read' && !b.is_borrowed); u.length ? showBook(u[Math.floor(Math.random() * u.length)].id) : toast(t('You have read every book. Time for a new one!')); },
    all: () => { skip.clear(); draw(); }, nil: () => { skip = new Set(books.map(b => b.id)); draw(); }, retry: boot
  };
  document.addEventListener('click', async e => {
    const el = e.target.closest('button'); if (!el) return;
    const d = el.dataset;
    if (d.modeSet || d.colorSet) { window.libraryTheme.set({ mode: d.modeSet, color: d.colorSet }); look(); return $(d.modeSet ? `[data-mode-set=${d.modeSet}]` : `[data-color-set=${d.colorSet}]`).focus(); }
    if (visitor.click(d)) return;
    try { if (await panel.click(el, d)) return; if (d.do) return await acts[d.do](); } catch (z) { return toast(problem(z)); }
    if (d.tab) { tab = d.tab; mark(tab); draw(); return scrollTo(0, 0); }
    if (d.view) { view = d.view; try { localStorage.libraryView = view; } catch {} document.querySelectorAll('[data-view]').forEach(b => b.setAttribute('aria-pressed', b.dataset.view === view)); $('#order').innerHTML = order(); return drawResults(); }
    if ('cat' in d) { cat = d.cat; document.querySelectorAll('[data-cat]').forEach(b => b.setAttribute('aria-pressed', b.dataset.cat === cat)); return drawResults(); }
    if (d.st) { status = d.st; $('#status').value = status; drawResults(); return $('.sum').scrollIntoView({ block: 'start' }); }
    if (d.cover) { $('#f_cover').value = ''; $('#bform').dataset.found = `https://covers.openlibrary.org/b/id/${d.cover}-L.jpg`; drawPhoto(); $('#finder').hidden = true; return $('#shot').scrollIntoView({ block: 'center' }); }
    if (d.book) return showBook(d.book);
    if (d.edit) return form(books.find(b => b.id === d.edit));
    if (d.del || d.drop) {
      if (!d.sure) { d.sure = 1; el.textContent = d.del ? t('Really delete? This can’t be undone') : t('Really remove?'); return; }
      el.disabled = true;
      try {
        if (d.del) { await store.remove(d.del); books = books.filter(b => b.id !== d.del); dlg.close(); draw(); toast(t('Book deleted.')); }
        else { await store.removeMember(d.drop); drawMembers(); }
      } catch (x) { el.disabled = false; toast(problem(x)); }
    }
    if (d.back) {
      el.disabled = true;
      try { const s = await store.save({ id: d.back, is_borrowed: false, borrowed_by: null, borrowed_on: null, due_on: null }); await loans(); books = books.map(b => b.id === s.id ? s : b); draw(); if (dlg.open) showBook(s.id); toast(t('Marked as returned.')); }
      catch (x) { el.disabled = false; toast(problem(x)); }
    }
  });
  document.addEventListener('input', e => {
    const t = e.target;
    panel.change(t); visitor.input(t);
    if (t.id === 'q') { q = t.value; drawResults(); }
    if (t.id === 'order') { view === 'shelf' ? group = t.value : sort = t.value; try { localStorage.libraryOrder = JSON.stringify({ group, sort }); } catch {} drawResults(); }
    if (t.dataset.rs) quickStatus(t);
    if (t.id === 'status') { status = t.value; drawResults(); }
    if (t.id === 'paste') peek();
    if (['f_cover', 'f_title', 'f_author', 'f_category'].includes(t.id)) drawPhoto();
    if (t.dataset.tag) { t.checked ? skip.delete(t.dataset.tag) : skip.add(t.dataset.tag); countTags(); }
  });
  document.addEventListener('keydown', e => { if (e.key === 'Enter' && e.target.id === 'f_find') { e.preventDefault(); findCovers(); } if (e.key === 'Enter' && e.target.id === 'f_isbn' && !e.target.closest('form').dataset.id) { e.preventDefault(); lookup(); } });
  document.addEventListener('submit', async e => {
    e.preventDefault();
    const el = e.target, d = Object.fromEntries(new FormData(el)), btn = e.submitter;
    if (el.id === 'bform') return saveForm(el, btn?.value === 'next');
    if (btn) btn.disabled = true;
    try {
      if (await panel.submit(el, d)) { if (btn?.isConnected) btn.disabled = false; return; }
      if (el.id === 'login') { await store.login(d.email.trim(), d.password); return await boot(); }
      if (el.id === 'lend') {
        if (d.due && d.due < d.on) throw new Error(t('The due date can’t be before the loan date.'));
        const s = await store.save({ id: el.dataset.id, is_borrowed: true, borrowed_by: d.who.trim(), borrowed_on: d.on, due_on: d.due || null }); await loans();
        books = books.map(b => b.id === s.id ? s : b); draw(); showBook(s.id); toast(t('Loan saved.'));
      }
      if (el.id === 'mform') { $('#merr').textContent = ''; await store.addMember(d.email, d.name.trim()); el.reset(); drawMembers(); toast(t('Member added.')); }
      if (el.id === 'bulkform') {
        const all = parse($('#paste').value), fills = all.filter(r => r.fill).map(r => r.fill), rows = all.filter(r => !r.dup).map(({ dup, was, ...r }) => ({ title: r.title, author: r.author ?? null, category: r.category ?? null, shelf_location: r.shelf_location ?? null, publisher: r.publisher ?? null, purchase_date: r.purchase_date, purchase_price: r.purchase_price, isbn: r.isbn, publication_year: r.publication_year, ...(x ? { total_pages: r.total_pages } : {}), language: /[\u0980-\u09ff]/.test(r.title) ? 'Bangla' : null, reading_status: 'Unread' }));
        const s = rows.length ? await store.saveMany(rows) : []; books = [...s, ...books];
        // New books are saved by now, so a retry after an error cannot add them twice
        for (const f of fills) { const b = await store.save(f); books = books.map(o => o.id === b.id ? { ...o, ...b } : o); }
        dlg.close(); draw(); toast([s.length && `${num(s.length)}${t(' books added.', s.length)}`, fills.length && `${num(fills.length)}${t(' books corrected or filled in.', fills.length)}`].filter(Boolean).join(' '));
      }
    } catch (x) { const t = problem(x), at = el.querySelector('.warn'); at && el.id !== 'lend' ? at.textContent = t : toast(t); }
    if (btn?.isConnected) btn.disabled = false;
  });

  /* ---------- Start ---------- */
  function loginPage(back) {
    root.innerHTML = `<form id="login" class="login"><div class="row apart">${back ? `<button type="button" class="btn" data-do="home">${t('Back')}</button>` : '<span></span>'}<div class="row">${langBtn()}</div></div>${stack()}<h1>${t('My Library')}</h1><p class="soft">${t('For family only. Log in once and this device will remember you.')}</p><label><span>${t('Email')}</span><input id="lmail" name="email" type="email" autocomplete="username" required></label><label><span>${t('Password')}</span><input id="lpass" name="password" type="password" autocomplete="current-password" required></label><button class="btn main">${t('Log in')}</button><p class="warn" role="alert"></p></form>`;
  }
  const stop = (t, p, b) => root.innerHTML = `<div class="none" style="padding-top:22vh"><h2>${t}</h2><p class="soft">${esc(p)}</p><div class="row" style="justify-content:center">${b}${langBtn()}</div></div>`;
  // A family member's own reading state goes over the one stored on the book
  const own = m => ({ reading_status: m?.reading_status || 'Unread', current_page: m?.current_page ?? null, rating: m?.rating ?? null, started_on: m?.started_on || null, finished_on: m?.finished_on || null });
  async function load() {
    [books, x] = await Promise.all([store.list(), store.extras().catch(e => { if (/schema cache|does not exist/i.test(e.message)) return null; throw e; })]);
    if (x && !owner()) books = books.map(b => ({ ...b, ...own(x.mine.find(m => m.book_id === b.id)) }));
  }
  async function boot() {
    try {
      const ask = new URLSearchParams(live ? location.search : ''), code = ask.get('b') || ask.get('id');
      me = await store.session(); visiting = false; tab = 'home';
      if (!me) {
        const s = await store.publicSite().catch(e => { if (/schema cache|does not exist/i.test(e.message)) return null; throw e; });
        if (!s?.is_open) return loginPage();
        visiting = true; visitor.open(s, false);
        const b = code && visitor.find(code);
        if (b) { history.replaceState(null, '', location.pathname); visitor.show(b); } else if (code) { visiting = false; loginPage(true); }
        return;
      }
      if (!me.role) return stop(t('You are not a member yet'), `${me.email}${t(' is logged in. Ask the library owner to add you.')}`, `<button class="btn main" data-do="retry">${t('Check again')}</button><button class="btn" data-do="logout">${t('Log out')}</button>`);
      await load(); draw();
      const id = code && (books.find(b => same(b.book_code) === same(code))?.id || code);
      if (id) { history.replaceState(null, '', location.pathname); showBook(id); }
    } catch (e) { stop(t('The library could not be opened'), problem(e), `<button class="btn main" data-do="retry">${t('Try again')}</button>`); }
  }
  try { if (['list', 'grid'].includes(localStorage.libraryView)) view = localStorage.libraryView;
    const o = JSON.parse(localStorage.libraryOrder || '{}');
    if (['shelf_location', 'author', 'category'].includes(o.group)) group = o.group;
    if (o.sort in SORTS) sort = o.sort;
  } catch {}
  boot();
  return { boot };
}

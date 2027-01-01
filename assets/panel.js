// The private side: overview, authors, categories, shelves, reading, notes, reports and settings.
// c holds the shared tools and data from app.js. c.x holds everything beyond the books themselves.
export function makePanel(c) {
  const { store, t, num, esc, day, today, iso, same, icon, coverHtml, shelfName, toast, problem, live } = c;
  const $ = s => document.querySelector(s);
  const pageHead = (title, text = '', end = '') => `<div class="row apart head"><div><h1>${title}</h1>${text ? `<p class="soft">${text}</p>` : ''}</div>${end}</div>`;
  const needs = title => `${pageHead(title)}<div class="box"><h3>${t('One step left')}</h3><p style="margin-top:6px">${t('Run setup/upgrade-2.sql once in the Supabase SQL Editor to use this page.')}</p></div>`;
  const pct = (a, b) => b ? Math.min(100, Math.round(a / b * 100)) : 0;
  const year = () => new Date().getFullYear();
  const plainYear = y => Number(y).toLocaleString(c.loc(), { useGrouping: false });
  const stars = n => n ? `<span class="stars" role="img" aria-label="${num(n)}/${num(5)}">${'★'.repeat(n)}<i>${'★'.repeat(5 - n)}</i></span>` : '';
  const mini = (b, more = '') => `<button class="mrow" data-book="${esc(b.id)}">${coverHtml(b)}<span class="what"><strong>${esc(b.title)}</strong><em>${esc(b.author || '')}</em>${more}</span></button>`;
  const progress = b => b.total_pages ? `<span class="bar thin"><i style="width:${pct(b.current_page || 0, b.total_pages)}%"></i></span><small>${t('Page {a} of {b}').replace('{a}', num(b.current_page || 0)).replace('{b}', num(b.total_pages))}</small>` : b.current_page ? `<small>${t('Page {a}').replace('{a}', num(b.current_page))}</small>` : '';
  const tally = f => { const m = new Map(); for (const b of c.books) { const k = b[f] || ''; m.set(k, (m.get(k) || 0) + 1); } return [...m].sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0], 'bn', { numeric: true })); };
  const bars = (title, rows, none) => rows.length ? `<section class="card"><h2>${title}</h2>${rows.map(([k, n]) => `<div class="stat"><span>${esc(k || none)}</span><b>${num(n)}</b><i style="width:${n / Math.max(...rows.map(r => r[1])) * 100}%"></i></div>`).join('')}</section>` : '';
  const columns = (title, rows) => `<section class="card wide"><h2>${title}</h2><div class="columns">${rows.map(([k, n]) => `<div><b>${n ? num(n) : ''}</b><i style="height:${n / Math.max(1, ...rows.map(r => r[1])) * 100}%"></i><span>${k}</span></div>`).join('')}</div></section>`;
  const byId = id => c.books.find(b => b.id === id);
  const finished = y => c.books.filter(b => b.reading_status === 'Read' && String(b.finished_on || '').startsWith(y));
  const pages = s => s.from_page != null && s.to_page != null ? s.to_page - s.from_page + 1 : 0;
  const lastMonths = () => Array.from({ length: 12 }, (_, i) => { const d = new Date(); d.setDate(1); d.setMonth(d.getMonth() - 11 + i); return [iso(d).slice(0, 7), d.toLocaleDateString(c.loc(), { month: 'short' })]; });

  /* ---------- Overview ---------- */
  function home() {
    const books = c.books, out = books.filter(b => b.is_borrowed), late = out.filter(b => b.due_on && b.due_on < today()), now = books.filter(b => b.reading_status === 'Reading');
    const kpi = (n, label, tab) => `<button class="kpi" data-tab="${tab}"><b>${num(n)}</b><span>${label}</span></button>`;
    const fresh = [...books].sort((a, b) => -c.bySerial(a, b)).slice(0, 6), s = c.x?.settings, open = books.filter(b => b.is_public).length;
    return `${pageHead(t('Overview'), '', `<div class="row"><button class="btn main" data-do="new">${t('Add book')}</button>${c.x ? `<button class="btn" data-do="log">${t('Log reading')}</button>` : ''}</div>`)}
      ${c.x ? '' : `<div class="box"><b>${t('New pages are ready.')}</b> ${t('Run setup/upgrade-2.sql once in the Supabase SQL Editor to use them.')}</div>`}
      <div class="kpis">${kpi(new Set(books.map(c.key)).size, t('Titles'), 'books')}${kpi(books.length, t('Copies'), 'shelves')}${kpi(c.uniq('author').length, t('Authors'), 'authors')}${kpi(now.length, t('Reading now'), 'reading')}${kpi(books.filter(b => b.reading_status === 'Read').length, t('Read'), 'reports')}${kpi(out.length, t('On loan'), 'loans')}</div>
      <div class="dash">
        ${late.length ? `<section class="card alert"><h2>${t('Overdue')}</h2>${late.map(b => mini(b, `<small class="warn">${esc(b.borrowed_by || t('Someone'))}, ${day(b.due_on)}</small>`)).join('')}</section>` : ''}
        <section class="card"><h2>${t('Reading now')}</h2>${now.length ? now.slice(0, 5).map(b => mini(b, progress(b))).join('') : `<p class="soft">${t('No book is open right now.')}</p><button class="btn" data-do="pick" style="margin-top:12px">${t('Pick a book for me')}</button>`}</section>
        ${c.x ? goalCard() : ''}
        ${s ? `<section class="card"><h2>${t('Public site')}</h2><p>${s.is_open ? t('On') : t('Off')}, ${num(open)}${t(' public books', open)}</p><div class="row" style="margin-top:12px"><button class="btn" data-tab="settings">${t('Change')}</button>${s.is_open ? `<button class="btn" data-do="visit">${t('View it')}</button>` : ''}</div></section>` : ''}
        ${books.length ? `<section class="card wide"><h2>${t('Added last')}</h2><div class="covers six">${fresh.map(c.volume).join('')}</div></section>` : `<section class="card wide none">${c.stack()}<h2>${t('The shelves are empty')}</h2><div class="row" style="justify-content:center;margin-top:12px"><button class="btn main" data-do="new">${t('Add book')}</button><button class="btn" data-do="bulk">${t('Add many')}</button></div></section>`}
      </div>`;
  }

  /* ---------- Authors, categories, publishers, shelves ---------- */
  function authors() {
    const info = new Map((c.x?.authors || []).map(a => [a.name, a]));
    return `${pageHead(t('Authors'), t('Rename an author here and every book follows. Give two the same name to join them.'))}
      <div class="cardgrid">${tally('author').filter(r => r[0]).map(([name, n]) => { const a = info.get(name); return `<section class="card person"><div class="face0">${esc([...new Intl.Segmenter('bn').segment(name)][0].segment)}</div><div><h3>${esc(name)}</h3><p class="small soft">${num(n)}${t(' books', n)}${a?.country ? ', ' + esc(a.country) : ''}</p>${a?.bio ? `<p class="small clip">${esc(a.bio)}</p>` : ''}<div class="row"><button class="btn slim" data-filter="${esc(name)}">${t('See books')}</button><button class="btn slim" data-author="${esc(name)}">${t('Edit')}</button></div></div></section>`; }).join('') || `<p class="soft">${t('No authors yet.')}</p>`}</div>`;
  }
  const nameList = (f, title, none, show = v => v) => `<section class="card"><h2>${title}</h2><ul class="names">${tally(f).map(([v, n], i) => `<li>${f === 'category' ? c.kindBook(v || 'other', i + 1) : ''}<span><b>${esc(v ? show(v) : none)}</b><small>${num(n)}${t(' books', n)}</small></span>${v ? `<button class="btn slim" data-rename="${f}" data-old="${esc(v)}">${t('Rename')}</button>` : ''}</li>`).join('')}</ul></section>`;
  const cats = () => `${pageHead(t('Categories and publishers'), t('Rename one here and every book follows. Give two the same name to join them.'))}<div class="dash two">${nameList('category', t('Categories'), t('No category'))}${nameList('publisher', t('Publishers'), t('No publisher'))}</div>`;
  function shelves() {
    const twins = [...c.books.reduce((m, b) => m.set(c.key(b), [...(m.get(c.key(b)) || []), b]), new Map()).values()].filter(l => l.length > 1), cond = c.books.filter(b => b.condition && b.condition !== 'Good');
    return `${pageHead(t('Copies and shelves'), t('Every serial number is one physical copy.'))}<div class="dash two">${nameList('shelf_location', t('Shelves'), t('No shelf set'), shelfName)}
      <section class="card"><h2>${t('Titles with more than one copy')}</h2>${twins.length ? twins.map(l => `<p><b>${esc(l[0].title)}</b></p><div class="row tight">${l.map(b => `<button class="btn slim" data-book="${esc(b.id)}">${esc(b.book_code)}</button>`).join('')}</div>`).join('') : `<p class="soft">${t('Every title has one copy.')}</p>`}
      ${c.x ? `<h2 style="margin-top:22px">${t('Needs care')}</h2>${cond.length ? cond.map(b => mini(b, `<small class="warn">${t(b.condition)}</small>`)).join('') : `<p class="soft">${t('No copy is marked worn, damaged or lost.')}</p>`}` : ''}</section></div>`;
  }
  const files = () => `${pageHead(t('Digital files'))}<div class="card none">${c.stack()}<h2>${t('Coming later')}</h2><p class="soft">${t('PDF and EPUB books will live here, visible only after logging in.')}</p></div>`;

  /* ---------- Reading ---------- */
  function goalCard() {
    const y = year(), goal = c.x.goals.find(g => g.year === y)?.target, done = finished(y).length;
    return `<section class="card goal"><h2>${t('Goal for {y}').replace('{y}', plainYear(y))}</h2>${goal ? `<div class="ring" style="--p:${pct(done, goal)}"><b>${num(done)}</b><span>${t('of {n}').replace('{n}', num(goal))}</span></div>` : `<p class="soft">${t('How many books do you want to finish this year?')}</p>`}
      <form id="goal" class="row" style="flex-wrap:nowrap"><input id="g_target" name="target" type="number" min="1" max="999" required value="${goal || ''}" aria-label="${t('Books this year')}" placeholder="${num(24)}"><button class="btn">${t('Set')}</button></form></section>`;
  }
  function streak() { const days = new Set(c.x.sessions.map(s => s.read_on)), d = new Date(); let n = 0; if (!days.has(iso(d))) d.setDate(d.getDate() - 1); while (days.has(iso(d))) { n++; d.setDate(d.getDate() - 1); } return n; }
  function reading() {
    if (!c.x) return needs(t('Reading|2'));
    const list = s => c.books.filter(b => b.reading_status === s), now = list('Reading'), ss = [...c.x.sessions].sort((a, b) => b.read_on.localeCompare(a.read_on) || String(b.created_at).localeCompare(String(a.created_at)));
    const days = Array.from({ length: 14 }, (_, i) => { const d = new Date(); d.setDate(d.getDate() - 13 + i); return [iso(d), num(d.getDate())]; });
    const part = (s, title) => list(s).length ? `<section class="card"><h2>${title}</h2>${list(s).map(b => mini(b, s === 'Read' ? stars(b.rating) : progress(b))).join('')}</section>` : '';
    return `${pageHead(t('Reading|2'), t('Only you see your reading diary.'), `<button class="btn main" data-do="log">${t('Log reading')}</button>`)}
      <div class="dash">${goalCard()}
        <section class="card"><h2>${t('This month')}</h2>${(() => { const m = ss.filter(s => s.read_on.startsWith(today().slice(0, 7))); return `<div class="trio"><div><b>${num(m.reduce((a, s) => a + pages(s), 0))}</b><span>${t('pages')}</span></div><div><b>${num(m.reduce((a, s) => a + (s.minutes || 0), 0))}</b><span>${t('minutes')}</span></div><div><b>${num(streak())}</b><span>${t('days in a row')}</span></div></div>`; })()}</section>
        <section class="card"><h2>${t('Reading now')}</h2>${now.length ? now.map(b => mini(b, progress(b))).join('') : `<p class="soft">${t('Open a book and set it to Reading.')}</p>`}</section>
        ${columns(t('Pages in the last 14 days'), days.map(([k, l]) => [l, ss.filter(s => s.read_on === k).reduce((a, s) => a + pages(s), 0)]))}
        ${part('Want to read', t('Want to read'))}${part('On hold', t('On hold'))}
        ${finished(year()).length ? `<section class="card"><h2>${t('Finished this year')}</h2>${finished(year()).map(b => mini(b, `${stars(b.rating)}<small>${day(b.finished_on)}</small>`)).join('')}</section>` : ''}
        ${ss.length ? `<section class="card"><h2>${t('Diary')}</h2><ul class="names">${ss.slice(0, 20).map(s => `<li><span><b>${esc(byId(s.book_id)?.title || '')}</b><small>${[day(s.read_on), s.to_page != null && t('Page {a}').replace('{a}', s.from_page != null ? num(s.from_page) + '–' + num(s.to_page) : num(s.to_page)), s.minutes && num(s.minutes) + ' ' + t('minutes')].filter(Boolean).join(' · ')}</small></span><button class="x small" data-unlog="${esc(s.id)}" aria-label="${t('Delete')}">×</button></li>`).join('')}</ul></section>` : ''}</div>`;
  }
  function logForm(id = '') {
    const pick = [...c.books].sort((a, b) => (b.reading_status === 'Reading') - (a.reading_status === 'Reading') || a.title.localeCompare(b.title, 'bn')), first = byId(id) || pick[0];
    if (!first) return toast(t('Add a book first.'));
    c.openDlg(t('Log reading'), `<form id="logform" class="grid"><label class="all"><span>${t('Book')}</span><select id="g_book" name="book_id">${pick.map(b => `<option value="${esc(b.id)}"${b.id === first.id ? ' selected' : ''}>${esc(b.title)}</option>`).join('')}</select></label>
      <label><span>${t('From page')}</span><input id="g_from" name="from_page" type="number" min="0" value="${first.current_page ? first.current_page + 1 : ''}"></label><label><span>${t('To page')}</span><input id="g_to" name="to_page" type="number" min="0"></label>
      <label><span>${t('Minutes')}</span><input id="g_min" name="minutes" type="number" min="0" max="1440"></label><label><span>${t('Date')}</span><input id="g_on" name="read_on" type="date" value="${today()}" max="${today()}" required></label>
      <p class="warn small all" role="alert"></p><button class="btn main all">${t('Save')}</button></form>`);
  }

  /* ---------- Notes ---------- */
  const KINDS = () => ({ note: t('Note'), quote: t('Quote'), review: t('Review') });
  const noteCard = (n, book) => `<article class="note ${n.kind}"><p>${esc(n.body)}</p><footer><span>${[book && esc(book.title), KINDS()[n.kind], n.page && t('Page {a}').replace('{a}', num(n.page))].filter(Boolean).join(' · ')}</span><label class="check"><input type="checkbox" data-share="${esc(n.id)}"${n.is_public ? ' checked' : ''}>${t('Public')}</label><button class="x small" data-unnote="${esc(n.id)}" aria-label="${t('Delete')}">×</button></footer></article>`;
  const noteForm = id => `<form id="nform" data-id="${esc(id)}" class="grid"><label class="all"><span>${t('Write a note, a favourite line or a review')}</span><textarea id="n_body" name="body" rows="3" required></textarea></label><label><span>${t('Kind')}</span><select id="n_kind" name="kind">${Object.entries(KINDS()).map(([k, v]) => `<option value="${k}">${v}</option>`).join('')}</select></label><label><span>${t('Page')}</span><input id="n_page" name="page" type="number" min="1"></label><button class="btn main all">${t('Save')}</button></form>`;
  let nq = '';
  const noteList = () => { const l = c.x.notes.filter(n => !nq || same(n.body + ' ' + (byId(n.book_id)?.title || '')).includes(same(nq))); return l.length ? l.map(n => noteCard(n, byId(n.book_id))).join('') : `<p class="soft">${c.x.notes.length ? t('Nothing found.') : t('Open a book to write your first note.')}</p>`; };
  const notes = () => c.x ? `${pageHead(t('Notes and reviews'), t('Private unless you tick Public.'))}<label class="search">${icon('find')}<input id="nq" type="search" value="${esc(nq)}" placeholder="${t('Search your notes')}" aria-label="${t('Search your notes')}"></label><div class="notes" id="nlist">${noteList()}</div>` : needs(t('Notes and reviews'));

  /* ---------- Reports ---------- */
  function reports() {
    const m = lastMonths(), spent = c.books.reduce((a, b) => a + Number(b.purchase_price || 0), 0), who = new Map();
    for (const l of c.x?.loans || []) if (l.borrower) who.set(l.borrower, (who.get(l.borrower) || 0) + 1);
    return `${pageHead(t('Reports'))}<div class="kpis">${c.statuses().map(([k, v]) => `<div class="kpi"><b>${num(c.books.filter(b => b.reading_status === k).length)}</b><span>${v}</span></div>`).join('')}</div>
      <div class="dash">${columns(t('Books added by month'), m.map(([k, l]) => [l, c.books.filter(b => String(b.created_at || '').startsWith(k)).length]))}
      ${c.x ? columns(t('Pages read by month'), m.map(([k, l]) => [l, c.x.sessions.filter(s => s.read_on.startsWith(k)).reduce((a, s) => a + pages(s), 0)])) : ''}
      ${bars(t('By category'), tally('category').slice(0, 10), t('No category'))}${bars(t('Most books by'), tally('author').filter(r => r[0]).slice(0, 10))}${bars(t('By shelf'), tally('shelf_location').map(([k, n]) => [k && shelfName(k), n]), t('No shelf set'))}${bars(t('Borrowed most often'), [...who].sort((a, b) => b[1] - a[1]).slice(0, 8))}
      ${spent ? `<section class="card"><h2>${t('Spent on books')}</h2><p class="big">${num(spent)}${t(' BDT')}</p><p class="small soft">${t('From {n} books with a price.').replace('{n}', num(c.books.filter(b => b.purchase_price).length))}</p></section>` : ''}</div>`;
  }

  /* ---------- Settings, public books, backup ---------- */
  function settings() {
    if (!c.x) return needs(t('Settings and backup'));
    const s = c.x.settings, box = (k, title, text) => `<label class="switch"><input type="checkbox" id="s_${k}" name="${k}"${s[k] ? ' checked' : ''}><span><b>${title}</b><small>${text}</small></span></label>`;
    return `${pageHead(t('Settings and backup'), '', s.is_open ? `<button class="btn" data-do="visit">${t('View public site')}</button>` : '')}<div class="dash two">
      <form id="sform" class="card"><h2>${t('Public site')}</h2>${box('is_open', t('Open the public site'), t('Anyone with the address can see the books you make public. Prices, shelves, private notes and borrowers are never shown.'))}
        <h3>${t('On the Reading Journey page')}</h3>${box('show_reading', t('Reading now'), t('Public books you are reading.'))}${box('show_finished', t('Finished books and ratings'), t('Public books you have read.'))}${box('show_goal', t('Goal for the year'), t('Your target and how many you have finished.'))}${box('show_notes', t('Shared notes and reviews'), t('Only notes you ticked Public, on public books.'))}
        <h3>${t('About')}</h3><label><span>${t('Library name')}</span><input id="s_title" name="site_title" maxlength="80" value="${esc(s.site_title)}" placeholder="${t('My Library')}"></label><label><span>${t('Short line under the name')}</span><input id="s_tagline" name="tagline" maxlength="160" value="${esc(s.tagline)}"></label><label><span>${t('About my library')}</span><textarea id="s_about" name="about" rows="5">${esc(s.about)}</textarea></label><label><span>${t('Contact (optional)')}</span><input id="s_contact" name="contact" value="${esc(s.contact)}"></label>
        <p class="warn small" role="alert"></p><button class="btn main">${t('Save')}</button></form>
      <div><section class="card"><h2>${t('Which books are public?')}</h2><p class="small soft" id="pcount">${publicCount()}</p><div class="row tight" style="margin:10px 0"><button class="btn slim" data-pubs="1">${t('Make all public')}</button><button class="btn slim" data-pubs="0">${t('Make all private')}</button></div>
        <ul class="names picks">${[...c.books].sort(c.bySerial).map(b => `<li><span><b>${esc(b.title)}</b><small>${esc([b.author, b.book_code].filter(Boolean).join(' · '))}</small></span><label class="check"><input type="checkbox" data-pub="${esc(b.id)}"${b.is_public ? ' checked' : ''} aria-label="${esc(t('Public') + ': ' + b.title)}">${t('Public')}</label><label class="check"><input type="checkbox" data-feat="${esc(b.id)}"${b.is_featured ? ' checked' : ''} aria-label="${esc(t('Featured') + ': ' + b.title)}">${t('Featured')}</label></li>`).join('')}</ul></section>
      <section class="card"><h2>${t('Backup')}</h2><p class="small soft">${t('A copy is saved by itself every day, and the last 14 are kept. Bring back restores deleted books; books that still exist stay as they are.')}</p><ul class="names" id="blist"><li class="soft">${t('Loading…')}</li></ul><div class="row"><button class="btn" data-do="backupNow">${t('Back up now')}</button>${live ? `<button class="btn" data-do="csv">${t('Download list')}</button><button class="btn" data-do="json">${t('Download everything')}</button>` : ''}</div><p class="small soft" style="margin-top:10px">${t('Download a copy now and then and keep it in Google Drive, in case the database itself is ever lost.')}</p></section></div></div>`;
  }
  const publicCount = () => { const n = c.books.filter(b => b.is_public).length; return t('{a} of {b} are public').replace('{a}', num(n)).replace('{b}', num(c.books.length)); };
  async function drawBackups() {
    try { const l = await store.backups(); if ($('#blist')) $('#blist').innerHTML = l.map(b => `<li><span><b>${new Date(b.taken_at).toLocaleString(c.loc(), { day: 'numeric', month: 'long', hour: 'numeric', minute: '2-digit' })}</b><small>${num(b.books)}${t(' books', b.books)}</small></span><button class="btn slim" data-restore="${esc(b.id)}">${t('Bring back')}</button></li>`).join('') || `<li class="soft">${t('No backup yet.')}</li>`; }
    catch (e) { if ($('#blist')) $('#blist').innerHTML = `<li class="warn">${esc(problem(e))}</li>`; }
  }
  const menu = () => `${pageHead(t('Menu'))}<div class="menu">${c.tabs().filter(k => k.id !== 'menu').map(k => `<button data-tab="${k.id}"><span class="dot">${icon(k.id)}</span>${k.label}</button>`).join('')}<button data-do="visit"><span class="dot">${icon('visit')}</span>${t('View public site')}</button><button data-do="logout"><span class="dot">${icon('logout')}</span>${t('Log out')}</button></div>`;

  /* ---------- Inside a book ---------- */
  function extra(b) {
    if (!c.x) return '';
    const mineNotes = c.owner() ? c.x.notes.filter(n => n.book_id === b.id) : [], hist = c.owner() ? c.x.loans.filter(l => l.book_id === b.id && l.returned_on) : [];
    return `<section class="box"><div class="row apart"><h3>${t('My reading')}</h3><select class="pill" data-rs="${esc(b.id)}" id="d-rs" aria-label="${t('Reading status')}">${c.statuses().map(([k, v]) => `<option value="${k}"${k === b.reading_status ? ' selected' : ''}>${v}</option>`).join('')}</select></div>
        ${progress(b)}<div class="row apart" style="margin-top:8px"><div class="rate" role="group" aria-label="${t('Rating')}">${[1, 2, 3, 4, 5].map(n => `<button data-rate="${n}" data-of="${esc(b.id)}" aria-label="${num(n)}/${num(5)}" aria-pressed="${b.rating === n}" class="${n <= (b.rating || 0) ? 'on' : ''}">★</button>`).join('')}</div><button class="btn slim" data-logfor="${esc(b.id)}">${t('Log reading')}</button></div>
        ${b.started_on || b.finished_on ? `<p class="small soft">${[b.started_on && t('Started ') + day(b.started_on), b.finished_on && t('Finished ') + day(b.finished_on)].filter(Boolean).join(', ')}</p>` : ''}</section>
      ${c.owner() ? `<details class="box"${mineNotes.length ? ' open' : ''}><summary>${t('Notes and reviews')}${mineNotes.length ? ` (${num(mineNotes.length)})` : ''}</summary>${mineNotes.map(n => noteCard(n)).join('')}${noteForm(b.id)}</details>
      <div class="box row"><label class="check"><input type="checkbox" data-pub="${esc(b.id)}"${b.is_public ? ' checked' : ''}>${t('Show on the public site')}</label><label class="check"><input type="checkbox" data-feat="${esc(b.id)}"${b.is_featured ? ' checked' : ''}>${t('Featured')}</label></div>
      ${hist.length ? `<details class="box"><summary>${t('Loan history')} (${num(hist.length)})</summary><ul class="names">${hist.map(l => `<li><span><b>${esc(l.borrower || t('Someone'))}</b><small>${[l.lent_on && day(l.lent_on), day(l.returned_on)].filter(Boolean).join(' – ')}</small></span></li>`).join('')}</ul></details>` : ''}` : ''}`;
  }
  const history = () => { const l = (c.x?.loans || []).filter(l => l.returned_on).sort((a, b) => b.returned_on.localeCompare(a.returned_on)); return l.length ? `<h2 style="margin:28px 0 6px">${t('Loan history')}</h2><ul class="names">${l.slice(0, 100).map(l => `<li><span><b>${esc(byId(l.book_id)?.title || '')}</b><small>${esc(l.borrower || t('Someone'))} · ${[l.lent_on && day(l.lent_on), day(l.returned_on)].filter(Boolean).join(' – ')}${l.due_on && l.returned_on > l.due_on ? ` · <span class="warn">${t('Returned late')}</span>` : ''}</small></span></li>`).join('')}</ul>` : ''; };

  /* ---------- Changes ---------- */
  // The owner's reading state sits on the book; everyone else has a row of their own
  async function saveReading(b, patch) {
    if (c.owner()) return c.put(await store.save({ id: b.id, ...patch }));
    const mine = await store.saveMine({ book_id: b.id, reading_status: b.reading_status, ...patch });
    c.x.mine = [...c.x.mine.filter(m => m.book_id !== b.id), mine]; c.put({ ...b, ...c.own(mine) });
  }
  const refresh = id => { c.draw(); if (id && c.dlg.open) c.showBook(id, true); };
  const acts = {
    log: () => logForm(),
    backupNow: async () => { await store.backupNow(); drawBackups(); toast(t('Backup saved.')); },
    json: async () => { const a = document.createElement('a'); a.href = URL.createObjectURL(new Blob([JSON.stringify({ saved: new Date().toISOString(), books: c.books, ...c.x }, null, 1)], { type: 'application/json' })); a.download = `library-${today()}.json`; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 5000); }
  };
  /** Handles a click if it belongs here. */
  async function click(el, d) {
    if (d.do && acts[d.do]) { await acts[d.do](); return true; }
    if (d.logfor) { logForm(d.logfor); return true; }
    if (d.filter != null) { c.search(d.filter); return true; }
    if (d.author != null) { const a = c.x?.authors.find(a => a.name === d.author) || {}; c.openDlg(t('Edit author'), `<form id="aform" data-old="${esc(d.author)}" class="grid"><label class="all"><span>${t('Name')}</span><input id="a_name" name="name" required value="${esc(d.author)}"></label>${c.x ? `<label class="all"><span>${t('Country')}</span><input id="a_country" name="country" value="${esc(a.country)}"></label><label class="all"><span>${t('About the author')}</span><textarea id="a_bio" name="bio" rows="5">${esc(a.bio)}</textarea></label>` : ''}<p class="warn small all" role="alert"></p><button class="btn main all">${t('Save')}</button></form>`); return true; }
    if (d.rename) { c.openDlg(t('Rename'), `<form id="rform" data-field="${d.rename}" data-old="${esc(d.old)}" class="grid"><label class="all"><span>${t('New name')}</span><input id="r_name" name="name" required value="${esc(d.old)}"></label><p class="warn small all" role="alert"></p><button class="btn main all">${t('Save')}</button></form>`); return true; }
    if (d.rate) { const b = byId(d.of), n = Number(d.rate); await saveReading(b, { rating: b.rating === n ? null : n }); refresh(b.id); return true; }
    if (d.unnote) { if (!d.sure) { d.sure = 1; el.textContent = t('Delete?'); el.classList.add('sure'); return true; } const n = c.x.notes.find(n => n.id === d.unnote); await store.removeNote(d.unnote); c.x.notes = c.x.notes.filter(n => n.id !== d.unnote); refresh(n.book_id); return true; }
    if (d.unlog) { if (!d.sure) { d.sure = 1; el.textContent = t('Delete?'); el.classList.add('sure'); return true; } await store.removeSession(d.unlog); c.x.sessions = c.x.sessions.filter(s => s.id !== d.unlog); c.draw(); return true; }
    if (d.pubs) { const on = d.pubs === '1'; if (on && !d.sure) { d.sure = 1; el.textContent = t('Show every book to anyone?'); return true; } c.putMany(await store.setMany(c.books.map(b => b.id), { is_public: on })); c.draw(); return true; }
    if (d.restore) { if (!d.sure) { d.sure = 1; el.textContent = t('Bring back deleted books?'); return true; } const n = await store.restore(d.restore); toast(n ? num(n) + t(' books came back.', n) : t('No deleted books in this backup.')); if (n) await c.reload(); return true; }
    return false;
  }
  async function change(el) {
    const d = el.dataset;
    if (d.pub || d.feat) { el.disabled = true; try { c.put(await store.save({ id: d.pub || d.feat, [d.pub ? 'is_public' : 'is_featured']: el.checked })); if ($('#pcount')) $('#pcount').textContent = publicCount(); } catch (e) { el.checked = !el.checked; toast(problem(e)); } el.disabled = false; }
    if (d.share) { try { const n = await store.saveNote({ id: d.share, is_public: el.checked }); c.x.notes = c.x.notes.map(x => x.id === n.id ? n : x); } catch (e) { el.checked = !el.checked; toast(problem(e)); } }
    if (el.id === 'nq') { nq = el.value; $('#nlist').innerHTML = noteList(); }
    if (el.id === 'g_book') { const b = byId(el.value); $('#g_from').value = b.current_page ? b.current_page + 1 : ''; }
  }
  /** Handles a form if it belongs here. Errors go back to app.js, which shows them. */
  async function submit(el, v) {
    const n = k => v[k] === '' || v[k] == null ? null : Number(v[k]);
    if (el.id === 'goal') { const g = await store.saveGoal({ year: year(), target: n('target') }); c.x.goals = [...c.x.goals.filter(x => x.year !== g.year), g]; c.draw(); toast(t('Goal set.')); return true; }
    if (el.id === 'logform') {
      const b = byId(v.book_id), s = { book_id: b.id, read_on: v.read_on, from_page: n('from_page'), to_page: n('to_page'), minutes: n('minutes') };
      if (s.to_page == null && !s.minutes) throw new Error(t('Enter the last page or the minutes.'));
      if (s.from_page != null && s.to_page != null && s.to_page < s.from_page) throw new Error(t('The last page can’t be before the first.'));
      if (b.total_pages && s.to_page > b.total_pages) throw new Error(t('This book has {n} pages.').replace('{n}', num(b.total_pages)));
      if (s.to_page == null) s.from_page = null;
      c.x.sessions.push(await store.addSession(s));
      const p = {}, done = b.total_pages && s.to_page === b.total_pages;
      if (s.to_page > (b.current_page || 0)) p.current_page = s.to_page;
      if (done) p.reading_status = 'Read'; else if (b.reading_status !== 'Reading' && b.reading_status !== 'Read') p.reading_status = 'Reading';
      if (Object.keys(p).length) await saveReading(b, p);
      c.dlg.close(); c.draw(); toast(done ? t('Finished! Well done.') : t('Saved to your diary.')); return true;
    }
    if (el.id === 'nform') { c.x.notes.unshift(await store.saveNote({ book_id: el.dataset.id, kind: v.kind, body: v.body.trim(), page: n('page') })); refresh(el.dataset.id); toast(t('Note saved.')); return true; }
    if (el.id === 'aform' || el.id === 'rform') {
      const old = el.dataset.old, name = v.name.normalize('NFC').trim(), f = el.dataset.field || 'author'; if (!name) throw new Error(t('Enter a name.'));
      if (name !== old) c.putMany(await store.rename(f, old, name));
      if (el.id === 'aform' && c.x) { const a = await store.saveAuthor({ name, country: v.country.trim() || null, bio: v.bio.trim() || null }, old); c.x.authors = [...c.x.authors.filter(x => x.name !== old && x.name !== name), a]; }
      c.dlg.close(); c.draw(); toast(t('Saved.')); return true;
    }
    if (el.id === 'sform') { const p = {}; for (const k of ['is_open', 'show_reading', 'show_finished', 'show_goal', 'show_notes']) p[k] = k in v; for (const k of ['site_title', 'tagline', 'about', 'contact']) p[k] = v[k].trim() || null; c.x.settings = await store.saveSettings(p); c.draw(); toast(t('Saved.')); return true; }
    return false;
  }
  return { pages: { home, authors, cats, shelves, files, reading, notes, reports, settings, menu }, extra, history, saveReading, click, change, submit, after: tab => tab === 'settings' && c.x && drawBackups() };
}

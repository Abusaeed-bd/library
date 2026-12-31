// The public website. It only ever receives what public_site() in the database allows.
export function makeVisitor(c) {
  const { t, num, esc, day, same, icon } = c;
  const $ = s => document.querySelector(s);
  let site = null, tab = 'home', q = '', cat = '', author = '', admin = false;
  const name = () => site.site_title || t('My Library');
  const tabs = () => [['home', t('Home')], ['books', t('Books')], ['authors', t('Authors')], ['cats', t('Categories')], ...(site.books.some(b => b.is_featured) ? [['featured', t('Featured books')]] : []),
    ...(site.show_reading || site.show_finished || site.show_goal || site.show_notes ? [['journey', t('Reading Journey')]] : []), ['about', t('About my library')]];
  const uniq = f => [...new Set(site.books.map(b => b[f]).filter(Boolean))].sort((a, b) => a.localeCompare(b, 'bn', { numeric: true }));
  const vol = b => `<button class="vol" data-pbook="${esc(b.id)}">${c.coverHtml(b)}<strong>${esc(b.title)}</strong><small>${esc(b.author || '')}</small></button>`;
  const grid = l => `<div class="covers">${l.map(vol).join('')}</div>`;
  const band = (title, body, go) => `<section class="pband"><div class="row apart"><h2>${title}</h2>${go ? `<button class="btn slim" data-ptab="${go}">${t('See all')}</button>` : ''}</div>${body}</section>`;
  const found = () => site.books.filter(b => (!cat || b.category === cat) && (!author || b.author === author) && (!q || [b.title, b.author, b.category, b.isbn, b.publisher].some(v => same(v).includes(same(q)))));
  const stars = n => n ? `<span class="stars" role="img" aria-label="${num(n)}/${num(5)}">${'★'.repeat(n)}<i>${'★'.repeat(5 - n)}</i></span>` : '';
  const kinds = () => `<div class="pkinds">${uniq('category').map((k, i) => { const n = site.books.filter(b => b.category === k).length; return `<button data-pcat="${esc(k)}">${c.kindBook(k, i + 1)}<b>${esc(k)}</b><small>${num(n)}${t(' books', n)}</small></button>`; }).join('')}</div>`;
  const results = () => { const l = found(); return l.length ? grid(l) : `<div class="none"><h2>${t('No matching books')}</h2><button class="btn" data-ptab="books" style="margin-top:12px">${t('Show all books')}</button></div>`; };
  const noteCard = n => { const b = site.books.find(b => b.id === n.book_id); return `<article class="note ${esc(n.kind)}"><p>${esc(n.body)}</p><footer><span>${[b && esc(b.title), n.page && t('Page {a}').replace('{a}', num(n.page))].filter(Boolean).join(' · ')}</span></footer></article>`; };

  const pages = {
    home: () => { const feat = site.books.filter(b => b.is_featured), now = site.books.filter(b => b.reading), a = uniq('author').length;
      return `<section class="hero"><div><h1>${esc(name())}</h1><p>${esc(site.tagline || t('The books on my shelves, and the ones I am reading.'))}</p>${site.books.length ? `<p class="soft">${num(site.books.length)}${t(' books', site.books.length)}, ${num(a)}${t(' authors.', a)}</p><button class="btn main" data-ptab="books">${t('Browse the books')}</button>` : `<p class="soft">${t('No books are on show yet.')}</p>`}</div><div class="heroart">${c.stack()}</div></section>
      ${feat.length ? band(t('Featured books'), grid(feat.slice(0, 6)), feat.length > 6 && 'featured') : ''}${now.length ? band(t('Reading now'), grid(now), 'journey') : ''}${uniq('category').length ? band(t('Categories'), kinds()) : ''}${!feat.length && site.books.length ? band(t('Books'), grid([...site.books].reverse().slice(0, 12)), 'books') : ''}`; },
    books: () => `<h1>${author ? esc(author) : cat ? esc(cat) : t('Books')}</h1>${author ? authorCard(author) : ''}<div class="find" style="margin-top:14px"><label class="search">${icon('find')}<input id="pq" type="search" value="${esc(q)}" placeholder="${t('Search by title, author or category')}" aria-label="${t('Search books')}"></label><select id="pcat" aria-label="${t('Category')}"><option value="">${t('All categories')}</option>${uniq('category').map(k => `<option${k === cat ? ' selected' : ''}>${esc(k)}</option>`).join('')}</select></div><div id="presults">${results()}</div>`,
    authors: () => `<h1>${t('Authors')}</h1><div class="cardgrid">${uniq('author').map(a => { const n = site.books.filter(b => b.author === a).length, i = site.authors.find(x => x.name === a); return `<button class="card person" data-pauthor="${esc(a)}"><span class="face0">${esc([...new Intl.Segmenter('bn').segment(a)][0].segment)}</span><span><b>${esc(a)}</b><small>${num(n)}${t(' books', n)}${i?.country ? ', ' + esc(i.country) : ''}</small></span></button>`; }).join('')}</div>`,
    cats: () => `<h1>${t('Categories')}</h1>${kinds()}`,
    featured: () => `<h1>${t('Featured books')}</h1>${grid(site.books.filter(b => b.is_featured))}`,
    journey: () => { const now = site.books.filter(b => b.reading), done = site.books.filter(b => b.finished).sort((a, b) => String(b.finished_on || '').localeCompare(String(a.finished_on || ''))), g = site.goal;
      return `<h1>${t('Reading Journey')}</h1>${g ? `<section class="hero slimhero"><div class="ring" style="--p:${Math.min(100, Math.round(g.done / g.target * 100))}"><b>${num(g.done)}</b><span>${t('of {n}').replace('{n}', num(g.target))}</span></div><h2>${t('Goal for {y}').replace('{y}', Number(g.year).toLocaleString(c.loc(), { useGrouping: false }))}</h2></section>` : ''}
      ${now.length ? band(t('Reading now'), grid(now)) : ''}${done.length ? band(t('Finished books'), `<div class="covers">${done.map(b => vol(b).replace('</button>', `${stars(b.rating)}${b.finished_on ? `<span class="small soft">${day(b.finished_on)}</span>` : ''}</button>`)).join('')}</div>`) : ''}${site.notes.length ? band(t('Notes and reviews'), `<div class="notes">${site.notes.map(noteCard).join('')}</div>`) : ''}${!g && !now.length && !done.length && !site.notes.length ? `<p class="soft">${t('Nothing to show yet.')}</p>` : ''}`; },
    about: () => `<h1>${t('About my library')}</h1><div class="about"><div>${(site.about || t('A home library, kept with care and shared with friends.')).split(/\n+/).map(p => `<p>${esc(p)}</p>`).join('')}${site.contact ? `<p><b>${t('Contact')}:</b> ${esc(site.contact)}</p>` : ''}</div>${c.stack()}</div>`
  };
  const authorCard = a => { const i = site.authors.find(x => x.name === a); return i && (i.bio || i.country) ? `<p class="bio">${esc([i.country, i.bio].filter(Boolean).join('. '))}</p>` : ''; };

  function draw() {
    if (!tabs().some(x => x[0] === tab)) tab = 'home';
    c.root.innerHTML = `<div class="pub"><header class="ptop"><b>${esc(name())}</b><nav class="pnav" aria-label="${t('Menu')}">${tabs().map(([k, l]) => `<button data-ptab="${k}"${k === tab ? ' aria-current="page"' : ''}>${l}</button>`).join('')}</nav><div class="pacts">${c.langBtn()}${admin ? `<button class="btn main" data-do="leave">${t('Back to my panel')}</button>` : `<button class="btn" data-do="login">${t('Log in')}</button>`}</div></header><main>${pages[tab]()}</main></div>`;
    $('.pnav [aria-current]')?.scrollIntoView({ block: 'nearest', inline: 'center' });
    if (c.live) document.title = name();
  }
  function show(b) {
    const rows = [[t('Author'), b.author], [t('Category'), b.category], [t('Publisher'), b.publisher], [t('Year'), b.publication_year && Number(b.publication_year).toLocaleString(c.loc(), { useGrouping: false })], [t('Language'), b.language && t(b.language)], [t('Pages'), b.total_pages && num(b.total_pages)], ['ISBN', b.isbn]].filter(r => r[1]);
    c.openDlg(b.title, `<div class="book"><div>${c.coverHtml(b)}</div><div>${b.reading ? `<span class="pill Reading">${t('Reading now')}</span>` : b.finished ? `<span class="pill Read">${t('Read')}</span> ${stars(b.rating)}` : ''}<dl>${rows.map(([k, v]) => `<dt>${k}</dt><dd>${esc(v)}</dd>`).join('')}</dl></div><div class="rest" style="grid-column:1/-1">${b.description ? `<p style="white-space:pre-line">${esc(b.description)}</p>` : ''}${site.notes.filter(n => n.book_id === b.id).map(noteCard).join('')}</div></div>`);
  }
  const go = k => { tab = k; q = cat = author = ''; draw(); scrollTo(0, 0); };
  function click(d) {
    if (d.ptab) { c.mark('p-' + d.ptab); go(d.ptab); return true; }
    if (d.pcat) { c.mark('p-books'); go('books'); cat = d.pcat; draw(); return true; }
    if (d.pauthor) { c.mark('p-books'); go('books'); author = d.pauthor; draw(); return true; }
    if (d.pbook) { show(site.books.find(b => b.id === d.pbook)); return true; }
    return false;
  }
  function input(el) { if (el.id === 'pq') q = el.value; else if (el.id === 'pcat') cat = el.value; else return; $('#presults').innerHTML = results(); }
  return { ready: () => !!site, open(data, asAdmin, at) { site = data; admin = asAdmin; tab = at || 'home'; draw(); }, find: code => site.books.find(b => same(b.book_code) === same(code) || b.id === code), show, click, input, draw, go };
}

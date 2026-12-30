// Draws a cover for every book from its title, author and category, so no photos are needed.
import { BN_KINDS } from './bn.js';

const KINDS = [
  ['crime', 'crime|thriller|mystery|detective'], ['story', 'short stor|stories'], ['poetry', 'poe'], ['history', 'histor|politic'],
  ['life', 'biograph|memoir|autobio'], ['faith', 'relig|islam|quran|hadith|faith|spirit'], ['science', 'scien|tech|math|physic|computer|space'],
  ['growth', 'self|business|career|motivat|money|health'], ['child', 'child|kid|comic|manga'], ['novel', 'novel|fiction|romance|classic|literature']
];
export function kindOf(category) {
  const c = String(category || '').normalize('NFC').toLowerCase();
  return KINDS.find(([k, words]) => new RegExp(words).test(c) || BN_KINDS[k].some(w => c.includes(w.normalize('NFC'))))?.[0] || 'other';
}

// Simple pictures on a 100 x 100 field. W is the light tone, G the gold one.
const W = '#fff6e9', G = '#f4b65a', S = '#00000030';
const ART = {
  novel: `<circle cx="66" cy="34" r="17" fill="${G}"/><path d="M0 74Q22 44 45 66T100 56V100H0Z" fill="${S}"/><path d="M0 86Q30 64 58 80T100 74V100H0Z" fill="${W}"/><path d="M27 72V54l9-7 9 7v20z" fill="${G}"/>`,
  poetry: `<path d="M22 84C24 48 44 20 82 14 80 46 62 68 34 72Z" fill="${W}"/><path d="M16 92C30 64 48 44 70 27" stroke="${S}" stroke-width="4" fill="none" stroke-linecap="round"/><path d="M44 88h38" stroke="${G}" stroke-width="5" stroke-linecap="round"/>`,
  story: `<path d="M36 20h28l12 34H24z" fill="${G}"/><path d="M47 54h6v26h-6z" fill="${W}"/><path d="M32 80h36v8H32z" fill="${W}"/><path d="M24 54h52l14 34H10z" fill="#ffffff22"/>`,
  history: `<path d="M14 34 50 12l36 22v6H14z" fill="${W}"/><path d="M22 46h11v32H22zM44.500 46h11v32h-11zM67 46h11v32H67z" fill="${G}"/><path d="M14 82h72v8H14z" fill="${W}"/>`,
  life: `<circle cx="50" cy="50" r="40" fill="${S}"/><circle cx="50" cy="40" r="15" fill="${G}"/><path d="M20 84c4-20 16-26 30-26s26 6 30 26z" fill="${W}"/>`,
  faith: `<path d="M50 8l12 18 21-4-4 21 18 12-18 12 4 21-21-4-12 18-12-18-21 4 4-21L3 55l18-12-4-21 21 4z" transform="translate(5 1) scale(.9)" fill="${W}"/><path d="M58 34a18 18 0 1 0 8 30 22 22 0 0 1-8-30z" fill="${G}"/>`,
  science: `<circle cx="50" cy="50" r="22" fill="${G}"/><path d="M32 42q18 10 38-4M30 56q22 10 40 0" stroke="${S}" stroke-width="4" fill="none"/><ellipse cx="50" cy="50" rx="44" ry="13" transform="rotate(-20 50 50)" fill="none" stroke="${W}" stroke-width="5"/><circle cx="16" cy="22" r="4" fill="${W}"/><circle cx="84" cy="80" r="5" fill="${W}"/>`,
  growth: `<path d="M6 88 40 34l16 24 10-14 28 44z" fill="${W}"/><path d="M40 34l9 14-9 6-9-6z" fill="${S}"/><path d="M40 34V10" stroke="${W}" stroke-width="3"/><path d="M41 10l20 7-20 8z" fill="${G}"/>`,
  child: `<path d="M56 8 84 38 52 62 30 32z" fill="${W}"/><path d="M56 8 52 62M30 32l54 6" stroke="${S}" stroke-width="3"/><path d="M52 62q-14 6-8 16t-14 14" stroke="${W}" stroke-width="3" fill="none"/><path d="M40 72l12 3-8 8zM28 86l11 4-9 6z" fill="${G}"/>`,
  crime: `<circle cx="42" cy="42" r="27" fill="#ffffff33" stroke="${W}" stroke-width="8"/><path d="M63 63 87 88" stroke="${G}" stroke-width="12" stroke-linecap="round"/><path d="M30 36q8-10 18-6" stroke="${W}" stroke-width="4" fill="none" stroke-linecap="round"/>`,
  other: `<path d="M50 92V42" stroke="${W}" stroke-width="5"/><path d="M50 50C20 52 14 34 14 18c22 0 36 10 36 32z" fill="${W}"/><path d="M50 66c0-22 14-32 36-32 0 18-8 32-36 32z" fill="${G}"/>`
};
const TONES = [['#d5484d', '#a93238'], ['#7b68ab', '#594a85'], ['#38608a', '#254463'], ['#428459', '#2d6241'], ['#2b7d85', '#1c5b62'], ['#96496f', '#6e3151'], ['#b96c1f', '#8b4d12']];
export const hash = s => { let h = 7; for (const c of String(s)) h = (h * 31 + c.codePointAt(0)) >>> 0; return h; };

export const art = kind => `<svg viewBox="0 0 100 100" aria-hidden="true">${ART[kind]}</svg>`;
const shell = ([c, d], face) => `<span class="bk" style="--c:${c};--d:${d}"><span class="face">${face}</span><i class="pages"></i><i class="rib"></i></span>`;

// A small book that stands for a category
export const kindBook = (category, i) => shell(TONES[i % TONES.length], category === null ? `<svg viewBox="0 0 100 100" aria-hidden="true"><path d="M14 14h32v32H14zM54 54h32v32H54z" fill="${W}"/><path d="M54 14h32v32H54zM14 54h32v32H14z" fill="${G}"/></svg>` : art(kindOf(category)));

export function bookCover(b, esc) {
  const h = hash(b.title + '|' + (b.author || '')), size = b.title.length > 34 ? ' xs' : b.title.length > 18 ? ' sm' : '';
  // Neighbouring serials get different colours
  const tone = TONES[(Number(String(b.book_code || '').match(/\d+/)?.[0]) || h) * 3 % TONES.length];
  if (b.cover_url) return shell(tone, `<img src="${esc(b.cover_url)}" alt="" loading="lazy">`);
  const words = `<b class="ti${size}">${esc(b.title)}</b>`, by = b.author ? `<em>${esc(b.author)}</em>` : '', pic = art(kindOf(b.category));
  return shell(tone, [words + pic + by, pic + words + by, `<span class="plate">${words}${by}</span>${pic}`][(h >>> 8) % 3]);
}

// The stack of books used on the banner, the empty library and the login page
export const stack = () => {
  const book = (y, x, w, [c, d], open) => open
    ? `<path d="M${x + 17} ${y}h${w - 17}v7H${x + 20}a10 10 0 0 0 0 20H${x + w}v7H${x + 17}a17 17 0 0 1 0-34z" fill="${c}"/><path d="M${x + 20} ${y + 7}h${w - 26}v20H${x + 20}a10 10 0 0 1 0-20z" fill="#fdf3e4"/><path d="M${x + 22} ${y + 14}h${w - 30}M${x + 22} ${y + 20}h${w - 30}" stroke="#e6d6c2" stroke-width="2"/><path d="M${x + w - 46} ${y + 7}h18v36l-9-7-9 7z" fill="#f4b65a"/>`
    : `<rect x="${x}" y="${y}" width="${w}" height="34" rx="8" fill="${c}"/><path d="M${x + 22} ${y}h9v34h-9zM${x + w - 31} ${y}h9v34h-9z" fill="${d}"/><rect x="${x + w / 2 - 26}" y="${y + 11}" width="52" height="12" rx="6" fill="${d}"/>`;
  return `<svg class="stack" viewBox="0 0 230 190" aria-hidden="true"><ellipse cx="115" cy="180" rx="108" ry="9" fill="#00000014"/>${book(146, 18, 196, TONES[2])}${book(112, 30, 180, TONES[0], true)}${book(78, 12, 186, TONES[3])}${book(44, 34, 168, TONES[1], true)}${book(10, 24, 160, TONES[6])}</svg>`;
};

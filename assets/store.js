// All database work happens here (Supabase)
import { createClient } from 'https://cdn.jsdelivr.net/npm/@supabase/supabase-js@2/+esm';
import { SUPABASE_URL, SUPABASE_ANON_KEY } from '../config.js';

const db = createClient(SUPABASE_URL, SUPABASE_ANON_KEY);
const ok = ({ data, error }) => { if (error) throw error; return data; };
let role = null;

export const store = {
  async session() {
    const { data: { session } } = await db.auth.getSession();
    if (!session) return null;
    const me = ok(await db.from('library_members').select('role,name').eq('user_id', session.user.id).maybeSingle());
    role = me?.role || null;
    return { role, email: session.user.email, name: me?.name };
  },
  async login(email, password) { ok(await db.auth.signInWithPassword({ email, password })); },
  async logout() { await db.auth.signOut({ scope: 'local' }); role = null; },
  async list() {
    const table = role === 'owner' ? 'books' : 'family_books', all = [];
    for (let from = 0; ; from += 1000) {
      const page = ok(await db.from(table).select('*').order('created_at', { ascending: false }).order('id').range(from, from + 999));
      all.push(...page);
      if (page.length < 1000) return all;
    }
  },
  async save(book) {
    const { id, ...row } = book;
    return ok(id ? await db.from('books').update(row).eq('id', id).select().single()
                 : await db.from('books').insert(row).select().single());
  },
  async saveMany(rows) { return ok(await db.from('books').insert(rows).select()); },
  async remove(id) { ok(await db.from('books').delete().eq('id', id)); },
  async uploadCover(id, blob) {
    const path = `${id}/${Date.now()}.jpg`, box = db.storage.from('book-covers');
    ok(await box.upload(path, blob, { contentType: 'image/jpeg' }));
    return box.getPublicUrl(path).data.publicUrl;
  },
  async members() { return ok(await db.from('library_members').select('*').order('role', { ascending: false })); },
  async addMember(email, name) { ok(await db.rpc('add_library_member', { member_email: email, member_name: name || null })); },
  async removeMember(id) { ok(await db.from('library_members').delete().eq('user_id', id)); },

  /* Added by setup/upgrade-2.sql */
  async publicSite() { return ok(await db.rpc('public_site')); },
  async extras() {
    const all = async (table, order) => { const rows = []; for (let from = 0; ; from += 1000) { const page = ok(await db.from(table).select('*').order(order, { ascending: false }).range(from, from + 999)); rows.push(...page); if (page.length < 1000) return rows; } };
    const [sessions, goals, authors] = await Promise.all([all('reading_sessions', 'created_at'), all('reading_goals', 'year'), all('library_authors', 'name')]);
    if (role !== 'owner') return { sessions, goals, authors, mine: await all('member_reading', 'book_id') };
    const [notes, loans, settings] = await Promise.all([all('library_notes', 'created_at'), store.loans(), db.from('library_settings').select('*').eq('id', 1).single().then(ok)]);
    return { sessions, goals, authors, notes, loans, settings };
  },
  async loans() { return ok(await db.from('library_loans').select('*').order('created_at', { ascending: false }).limit(1000)); },
  async saveMine(row) { return ok(await db.from('member_reading').upsert(row, { onConflict: 'user_id,book_id' }).select().single()); },
  async addSession(row) { return ok(await db.from('reading_sessions').insert(row).select().single()); },
  async removeSession(id) { ok(await db.from('reading_sessions').delete().eq('id', id)); },
  async saveGoal(row) { return ok(await db.from('reading_goals').upsert(row, { onConflict: 'user_id,year' }).select().single()); },
  async saveNote({ id, ...row }) { return ok(id ? await db.from('library_notes').update(row).eq('id', id).select().single() : await db.from('library_notes').insert(row).select().single()); },
  async removeNote(id) { ok(await db.from('library_notes').delete().eq('id', id)); },
  async saveAuthor(row, old) { if (old && old !== row.name) ok(await db.from('library_authors').delete().eq('name', old)); return ok(await db.from('library_authors').upsert(row).select().single()); },
  async rename(field, from, to) { return ok(await db.from('books').update({ [field]: to }).eq(field, from).select()); },
  async setMany(ids, patch) { const rows = []; for (let i = 0; i < ids.length; i += 100) rows.push(...ok(await db.from('books').update(patch).in('id', ids.slice(i, i + 100)).select())); return rows; },
  async saveSettings(patch) { return ok(await db.from('library_settings').update(patch).eq('id', 1).select().single()); },
  async backups() { return ok(await db.from('library_backups').select('id,taken_at,books').order('taken_at', { ascending: false })); },
  async backupNow() { ok(await db.rpc('backup_library_now')); },
  async restore(id) { return ok(await db.rpc('restore_library_books', { backup_id: Number(id) })); }
};

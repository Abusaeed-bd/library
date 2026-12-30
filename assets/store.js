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
  async removeMember(id) { ok(await db.from('library_members').delete().eq('user_id', id)); }
};

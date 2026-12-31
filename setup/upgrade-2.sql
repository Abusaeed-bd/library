-- Personal library: upgrade 2 (public site, reading diary, notes, loan history, automatic backup)
-- Run once after database.sql: paste all of this into Supabase > SQL Editor and press Run.
-- Safe to run again. It deletes no books. Nothing becomes public until you turn it on in the app.

begin;

do $$ begin
  if not exists (select 1 from public.library_members where role = 'owner') then
    raise exception 'Run setup/database.sql first.';
  end if;
end $$;

-- ---------- Books: new details ----------
alter table public.books
  add column if not exists description text,
  add column if not exists total_pages int,
  add column if not exists condition text,
  add column if not exists current_page int,
  add column if not exists rating smallint,
  add column if not exists started_on date,
  add column if not exists finished_on date,
  add column if not exists is_public boolean not null default false,
  add column if not exists is_featured boolean not null default false;

-- More reading states than before
do $$
declare c record;
begin
  for c in select conname from pg_constraint
           where conrelid = 'public.books'::regclass and contype = 'c' and pg_get_constraintdef(oid) like '%reading_status%'
  loop execute format('alter table public.books drop constraint %I', c.conname); end loop;
end $$;
update public.books set reading_status = 'Unread'
  where reading_status is null or reading_status not in ('Unread', 'Want to read', 'Reading', 'On hold', 'Read', 'Abandoned');
alter table public.books add constraint books_reading_status_check
  check (reading_status in ('Unread', 'Want to read', 'Reading', 'On hold', 'Read', 'Abandoned'));

-- ---------- Serial numbers: a restored book keeps its old one ----------
do $$
declare high bigint; last bigint;
begin
  create sequence if not exists public.book_serial_seq;
  select coalesce(max(nullif(right(regexp_replace(book_code, '\D', '', 'g'), 9), '')::bigint), 0) into high from public.books;
  select case when is_called then last_value else last_value - 1 end into last from public.book_serial_seq;
  perform setval('public.book_serial_seq', greatest(high, last) + 1, false);
end $$;
create or replace function public.set_book_serial() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if coalesce(current_setting('library.restoring', true), '') = 'yes' and new.book_code is not null then return new; end if;
  new.book_code := 'BK-' || lpad(nextval('public.book_serial_seq')::text, 4, '0');
  return new;
end $$;
drop trigger if exists zz_book_serial on public.books;
create trigger zz_book_serial before insert on public.books
  for each row execute function public.set_book_serial();

-- ---------- Reading: each person keeps their own ----------
-- The owner's state lives in books. Family members have a row of their own here.
create table if not exists public.member_reading (
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  book_id uuid not null references public.books(id) on delete cascade,
  reading_status text not null default 'Unread' check (reading_status in ('Unread', 'Want to read', 'Reading', 'On hold', 'Read', 'Abandoned')),
  current_page int, rating smallint, started_on date, finished_on date,
  primary key (user_id, book_id)
);
create table if not exists public.reading_sessions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  book_id uuid not null references public.books(id) on delete cascade,
  read_on date not null, from_page int, to_page int, minutes int, note text,
  created_at timestamptz not null default now(),
  check (from_page is null or to_page is null or to_page >= from_page), check (minutes is null or minutes >= 0)
);
create index if not exists reading_sessions_user on public.reading_sessions (user_id, read_on);
create table if not exists public.reading_goals (
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  year int not null, target int not null check (target > 0),
  primary key (user_id, year)
);

-- Start and finish dates fill themselves in
create or replace function public.set_reading_dates() returns trigger
language plpgsql set search_path = '' as $$
declare today date := (now() at time zone 'Asia/Dhaka')::date;
begin
  if tg_op = 'UPDATE' and new.reading_status is not distinct from old.reading_status then return new; end if;
  if new.reading_status = 'Reading' then
    new.started_on := coalesce(new.started_on, today);
    if tg_op = 'UPDATE' and new.finished_on is not distinct from old.finished_on then new.finished_on := null; end if;
  elsif new.reading_status = 'Read' and (tg_op = 'UPDATE' or tg_table_name = 'member_reading') then -- a book added as already read gets no date
    new.finished_on := coalesce(new.finished_on, today);
  end if;
  return new;
end $$;
drop trigger if exists reading_dates on public.books;
create trigger reading_dates before insert or update on public.books for each row execute function public.set_reading_dates();
drop trigger if exists reading_dates on public.member_reading;
create trigger reading_dates before insert or update on public.member_reading for each row execute function public.set_reading_dates();

-- ---------- Notes, quotes and reviews ----------
create table if not exists public.library_notes (
  id uuid primary key default gen_random_uuid(),
  book_id uuid not null references public.books(id) on delete cascade,
  kind text not null default 'note' check (kind in ('note', 'quote', 'review')),
  body text not null, page int, is_public boolean not null default false,
  created_at timestamptz not null default now()
);

-- ---------- Loan history: written by the database, so every app is covered ----------
create table if not exists public.library_loans (
  id uuid primary key default gen_random_uuid(),
  book_id uuid not null references public.books(id) on delete cascade,
  borrower text, lent_on date, due_on date, returned_on date,
  created_at timestamptz not null default now()
);
create unique index if not exists one_open_loan on public.library_loans (book_id) where returned_on is null;
create or replace function public.log_library_loan() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if coalesce(current_setting('library.restoring', true), '') = 'yes' then return null; end if;
  if new.is_borrowed then
    insert into public.library_loans (book_id, borrower, lent_on, due_on) values (new.id, new.borrowed_by, new.borrowed_on, new.due_on)
      on conflict (book_id) where returned_on is null do update set borrower = excluded.borrower, lent_on = excluded.lent_on, due_on = excluded.due_on;
  else
    update public.library_loans set returned_on = (now() at time zone 'Asia/Dhaka')::date where book_id = new.id and returned_on is null;
  end if;
  return null;
end $$;
drop trigger if exists log_loan on public.books;
create trigger log_loan after insert or update of is_borrowed, borrowed_by, borrowed_on, due_on on public.books
  for each row execute function public.log_library_loan();
insert into public.library_loans (book_id, borrower, lent_on, due_on)
  select id, borrowed_by, borrowed_on, due_on from public.books where is_borrowed on conflict do nothing;

-- ---------- Authors and settings ----------
create table if not exists public.library_authors (name text primary key, country text, bio text);
create table if not exists public.library_settings (
  id int primary key default 1 check (id = 1),
  is_open boolean not null default false,
  site_title text, tagline text, about text, contact text,
  show_reading boolean not null default false,
  show_finished boolean not null default false,
  show_goal boolean not null default false,
  show_notes boolean not null default false
);
insert into public.library_settings (id) values (1) on conflict do nothing;

-- ---------- Who may do what ----------
do $$
declare p record;
begin
  for p in select tablename, policyname from pg_policies where schemaname = 'public'
    and tablename in ('member_reading', 'reading_sessions', 'reading_goals', 'library_notes', 'library_loans', 'library_authors', 'library_settings', 'library_backups')
  loop execute format('drop policy %I on public.%I', p.policyname, p.tablename); end loop;
end $$;
create table if not exists public.library_backups (id bigint generated always as identity primary key, taken_at timestamptz not null default now(), books int not null, data jsonb not null);
alter table public.member_reading enable row level security;
alter table public.reading_sessions enable row level security;
alter table public.reading_goals enable row level security;
alter table public.library_notes enable row level security;
alter table public.library_loans enable row level security;
alter table public.library_authors enable row level security;
alter table public.library_settings enable row level security;
alter table public.library_backups enable row level security;
revoke all on public.member_reading, public.reading_sessions, public.reading_goals, public.library_notes, public.library_loans,
  public.library_authors, public.library_settings, public.library_backups from anon, authenticated;
grant select, insert, update, delete on public.member_reading, public.reading_sessions, public.reading_goals, public.library_notes, public.library_loans, public.library_authors to authenticated;
grant select, update on public.library_settings to authenticated;
grant select on public.library_backups to authenticated;
create policy "own reading" on public.member_reading for all to authenticated using (user_id = auth.uid() and public.is_library_member()) with check (user_id = auth.uid() and public.is_library_member());
create policy "own sessions" on public.reading_sessions for all to authenticated using (user_id = auth.uid() and public.is_library_member()) with check (user_id = auth.uid() and public.is_library_member());
create policy "own goals" on public.reading_goals for all to authenticated using (user_id = auth.uid() and public.is_library_member()) with check (user_id = auth.uid() and public.is_library_member());
create policy "owner notes" on public.library_notes for all to authenticated using (public.is_library_owner()) with check (public.is_library_owner());
create policy "owner loans" on public.library_loans for all to authenticated using (public.is_library_owner()) with check (public.is_library_owner());
create policy "members read authors" on public.library_authors for select to authenticated using (public.is_library_member());
create policy "owner authors" on public.library_authors for all to authenticated using (public.is_library_owner()) with check (public.is_library_owner());
create policy "owner settings" on public.library_settings for all to authenticated using (public.is_library_owner()) with check (public.is_library_owner());
create policy "owner backups" on public.library_backups for select to authenticated using (public.is_library_owner());

-- Family members see a little more about each book than before, still no prices, notes or borrowers
drop view if exists public.family_books;
create view public.family_books with (security_barrier = true) as
  select id, book_code, title, author, isbn, category, publisher, publication_year, language, description, total_pages,
         shelf_location, reading_status, cover_url, is_borrowed, created_at
  from public.books where public.is_library_member();
revoke all on public.family_books from public, anon, authenticated;
grant select on public.family_books to authenticated;

-- ---------- The public site: the only thing a stranger can read ----------
-- Every field is named here on purpose. Prices, private notes, shelves and borrowers are never included.
create or replace function public.public_site() returns jsonb
language sql stable security definer set search_path = '' as $$
  select case when not s.is_open then jsonb_build_object('is_open', false) else jsonb_build_object(
    'is_open', true, 'site_title', s.site_title, 'tagline', s.tagline, 'about', s.about, 'contact', s.contact,
    'show_reading', s.show_reading, 'show_finished', s.show_finished, 'show_goal', s.show_goal, 'show_notes', s.show_notes,
    'books', coalesce((select jsonb_agg(jsonb_build_object(
        'id', b.id, 'book_code', b.book_code, 'title', b.title, 'author', b.author, 'category', b.category, 'publisher', b.publisher,
        'publication_year', b.publication_year, 'language', b.language, 'isbn', b.isbn, 'description', b.description, 'total_pages', b.total_pages,
        'cover_url', b.cover_url, 'is_featured', b.is_featured,
        'reading', s.show_reading and b.reading_status = 'Reading',
        'finished', s.show_finished and b.reading_status = 'Read',
        'finished_on', case when s.show_finished then b.finished_on end,
        'rating', case when s.show_finished then b.rating end) order by b.book_code) from public.books b where b.is_public), '[]'),
    'authors', coalesce((select jsonb_agg(jsonb_build_object('name', a.name, 'country', a.country, 'bio', a.bio))
        from public.library_authors a where exists (select 1 from public.books b where b.is_public and b.author = a.name)), '[]'),
    'notes', case when s.show_notes then coalesce((select jsonb_agg(jsonb_build_object('book_id', n.book_id, 'kind', n.kind, 'body', n.body, 'page', n.page) order by n.created_at desc)
        from public.library_notes n join public.books b on b.id = n.book_id where n.is_public and b.is_public), '[]') else '[]' end,
    'goal', case when s.show_goal then (select jsonb_build_object('year', g.year, 'target', g.target,
        'done', (select count(*) from public.books b where b.reading_status = 'Read' and extract(year from b.finished_on) = g.year))
        from public.reading_goals g join public.library_members m on m.user_id = g.user_id and m.role = 'owner'
        where g.year = extract(year from now() at time zone 'Asia/Dhaka') limit 1) end
  ) end from public.library_settings s where s.id = 1
$$;
revoke execute on function public.public_site() from public;
grant execute on function public.public_site() to anon, authenticated;

-- ---------- Automatic backup ----------
create or replace function public.take_library_backup() returns void
language plpgsql security definer set search_path = '' as $$
begin
  insert into public.library_backups (books, data)
    select (select count(*) from public.books), jsonb_build_object(
      'books', (select coalesce(jsonb_agg(to_jsonb(x)), '[]') from public.books x),
      'notes', (select coalesce(jsonb_agg(to_jsonb(x)), '[]') from public.library_notes x),
      'loans', (select coalesce(jsonb_agg(to_jsonb(x)), '[]') from public.library_loans x),
      'sessions', (select coalesce(jsonb_agg(to_jsonb(x)), '[]') from public.reading_sessions x),
      'authors', (select coalesce(jsonb_agg(to_jsonb(x)), '[]') from public.library_authors x));
  delete from public.library_backups where id not in (select id from public.library_backups order by taken_at desc, id desc limit 14);
end $$;
revoke execute on function public.take_library_backup() from public, anon, authenticated;

create or replace function public.backup_library_now() returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.is_library_owner() then raise exception 'NOT_OWNER'; end if;
  perform public.take_library_backup();
end $$;
revoke execute on function public.backup_library_now() from public, anon;
grant execute on function public.backup_library_now() to authenticated;

-- Brings back deleted books with their serial, notes and history. Books that still exist are left as they are.
create or replace function public.restore_library_books(backup_id bigint) returns int
language plpgsql security definer set search_path = '' as $$
declare d jsonb; cols text; n int;
begin
  if not public.is_library_owner() then raise exception 'NOT_OWNER'; end if;
  select data into d from public.library_backups where id = backup_id;
  if d is null then raise exception 'NO_BACKUP'; end if;
  perform set_config('library.restoring', 'yes', true);
  select string_agg(quote_ident(column_name), ',') into cols from information_schema.columns
    where table_schema = 'public' and table_name = 'books' and is_generated = 'NEVER' and (d->'books'->0) ? column_name;
  if cols is null then return 0; end if;
  execute format('insert into public.books (%1$s) select %1$s from jsonb_populate_recordset(null::public.books, $1) on conflict do nothing', cols) using d->'books';
  get diagnostics n = row_count;
  insert into public.library_notes select x.* from jsonb_populate_recordset(null::public.library_notes, d->'notes') x where exists (select 1 from public.books b where b.id = x.book_id) on conflict do nothing;
  insert into public.library_loans select x.* from jsonb_populate_recordset(null::public.library_loans, d->'loans') x where exists (select 1 from public.books b where b.id = x.book_id) on conflict do nothing;
  insert into public.reading_sessions select x.* from jsonb_populate_recordset(null::public.reading_sessions, d->'sessions') x
    where exists (select 1 from public.books b where b.id = x.book_id) and exists (select 1 from auth.users u where u.id = x.user_id) on conflict do nothing;
  perform set_config('library.restoring', '', true);
  return n;
end $$;
revoke execute on function public.restore_library_books(bigint) from public, anon;
grant execute on function public.restore_library_books(bigint) to authenticated;

-- GitHub calls this every day. It keeps the database awake and takes the daily backup. It returns only the time.
create or replace function public.library_ping() returns timestamptz
language plpgsql volatile security definer set search_path = '' as $$
begin
  if not exists (select 1 from public.library_backups where taken_at > now() - interval '20 hours') then perform public.take_library_backup(); end if;
  return now();
end $$;
grant execute on function public.library_ping() to anon, authenticated;
select public.take_library_backup();

commit;

select (select count(*) from public.books) as total_books, (select count(*) from public.books where is_public) as public_books, (select count(*) from public.library_backups) as backups;

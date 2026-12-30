-- Personal library: database setup
-- Paste all of this into Supabase > SQL Editor and press Run.
-- With a single user in Authentication > Users, change nothing: that user becomes the owner.
-- With several users, replace YOUR_EMAIL_HERE below with the owner's email.
-- Safe to run again. It deletes no books or book data.

begin;

select set_config('library.owner_email', 'YOUR_EMAIL_HERE', true);

-- ---------- Books ----------
create table if not exists public.books (
  id uuid primary key default gen_random_uuid(),
  title text not null
);
alter table public.books
  add column if not exists book_code text,
  add column if not exists author text,
  add column if not exists isbn text,
  add column if not exists category text,
  add column if not exists publisher text,
  add column if not exists publication_year int,
  add column if not exists language text,
  add column if not exists shelf_location text,
  add column if not exists purchase_date date,
  add column if not exists purchase_price numeric(10,2),
  add column if not exists reading_status text default 'Unread',
  add column if not exists cover_url text,
  add column if not exists is_borrowed boolean not null default false,
  add column if not exists borrowed_by text,
  add column if not exists borrowed_on date,
  add column if not exists due_on date,
  add column if not exists notes text,
  add column if not exists created_at timestamptz not null default now();
-- A book can be added without an author
alter table public.books alter column author drop not null;

-- Serial numbers (BK-0001), set up only if the table has no numbering yet
do $$
declare has_auto boolean;
begin
  select (column_default is not null or is_generated = 'ALWAYS' or is_identity = 'YES') into has_auto
    from information_schema.columns
    where table_schema = 'public' and table_name = 'books' and column_name = 'book_code';
  if not has_auto and not exists (
    select 1 from pg_trigger where tgrelid = 'public.books'::regclass and not tgisinternal
  ) then
    create sequence if not exists public.book_code_seq;
    perform setval('public.book_code_seq',
      coalesce((select max(nullif(right(regexp_replace(book_code, '\D', '', 'g'), 9), '')::bigint) from public.books), 0) + 1, false);
    alter table public.books alter column book_code
      set default 'BK-' || lpad(nextval('public.book_code_seq')::text, 4, '0');
    update public.books set book_code = default where book_code is null;
    grant usage on sequence public.book_code_seq to authenticated;
  end if;
end $$;

-- ---------- Who can see the library ----------
create table if not exists public.library_members (
  user_id uuid primary key references auth.users(id) on delete cascade,
  email text not null,
  name text,
  role text not null default 'family' check (role in ('owner', 'family'))
);

create or replace function public.is_library_owner() returns boolean
language sql stable security definer set search_path = '' as
$$ select exists (select 1 from public.library_members where user_id = auth.uid() and role = 'owner') $$;

create or replace function public.is_library_member() returns boolean
language sql stable security definer set search_path = '' as
$$ select exists (select 1 from public.library_members where user_id = auth.uid()) $$;

do $$
declare e text := lower(trim(current_setting('library.owner_email')));
begin
  if not exists (select 1 from public.library_members where role = 'owner') then
    if e = 'your_email_here' then
      if (select count(*) from auth.users) <> 1 then
        raise exception 'There are % users in Authentication > Users. Replace YOUR_EMAIL_HERE above with the owner''s email and run this again.', (select count(*) from auth.users);
      end if;
      select lower(email) into e from auth.users;
    end if;
    insert into public.library_members (user_id, email, role)
      select id, email, 'owner' from auth.users where lower(email) = e
      on conflict (user_id) do update set role = 'owner';
    if not found then
      raise exception 'No user has this email: %. Create the user in Authentication > Users, then correct the email above.', e;
    end if;
  end if;
end $$;

-- The owner adds family members from inside the app
create or replace function public.add_library_member(member_email text, member_name text default null) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not public.is_library_owner() then raise exception 'NOT_OWNER'; end if;
  insert into public.library_members (user_id, email, name)
    select id, email, member_name from auth.users where lower(email) = lower(trim(member_email))
    on conflict (user_id) do update set name = excluded.name;
  if not found then raise exception 'NO_SUCH_USER'; end if;
end $$;
revoke execute on function public.add_library_member(text, text) from public, anon;
grant execute on function public.add_library_member(text, text) to authenticated;

-- ---------- Access rules: replace any earlier rules on these two tables ----------
do $$
declare p record;
begin
  for p in select tablename, policyname from pg_policies
           where schemaname = 'public' and tablename in ('books', 'library_members')
  loop execute format('drop policy %I on public.%I', p.policyname, p.tablename); end loop;
end $$;

alter table public.books enable row level security;
alter table public.library_members enable row level security;
revoke all on public.books, public.library_members from anon;
grant select, insert, update, delete on public.books to authenticated;
grant select, delete on public.library_members to authenticated;

create policy "owner manages books" on public.books for all to authenticated
  using (public.is_library_owner()) with check (public.is_library_owner());
create policy "see own membership" on public.library_members for select to authenticated
  using (user_id = auth.uid() or public.is_library_owner());
create policy "owner removes family" on public.library_members for delete to authenticated
  using (public.is_library_owner() and role = 'family');

-- Family members read this view. It leaves out prices, notes and borrowers' names.
drop view if exists public.family_books;
create view public.family_books with (security_barrier = true) as
  select id, book_code, title, author, isbn, category, publisher, publication_year, language,
         shelf_location, reading_status, cover_url, is_borrowed, created_at
  from public.books where public.is_library_member();
revoke all on public.family_books from public, anon, authenticated;
grant select on public.family_books to authenticated;

-- ---------- Cover images ----------
insert into storage.buckets (id, name, public) values ('book-covers', 'book-covers', true)
  on conflict (id) do nothing;
do $$
declare p record;
begin
  for p in select policyname from pg_policies where schemaname = 'storage' and tablename = 'objects'
           and (coalesce(qual, '') || coalesce(with_check, '')) like '%book-covers%'
  loop execute format('drop policy %I on storage.objects', p.policyname); end loop;
end $$;
create policy "book-covers owner manages" on storage.objects for all to authenticated
  using (bucket_id = 'book-covers' and public.is_library_owner())
  with check (bucket_id = 'book-covers' and public.is_library_owner());

-- ---------- Keep the database awake ----------
-- GitHub calls this once a day so the free plan does not pause the database. It returns only the time.
create or replace function public.library_ping() returns timestamptz
language sql volatile set search_path = '' as $$ select now() $$;
grant execute on function public.library_ping() to anon, authenticated;

commit;

-- The result shows the owner's email and the number of books
select (select email from public.library_members where role = 'owner' limit 1) as owner, (select count(*) from public.books) as total_books;

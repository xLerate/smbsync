import { appBar, button, buttons, caption, card, col, divider, field, row, surface, tap, text, type Component } from './a2ui';

export interface Screen {
  id: string;
  group: string;
  title: string;
  refs: string;
  note: string;
  components: Component[];
  overlayOf?: string;
  overlayKind?: 'dialog' | 'sheet';
  autoNext?: { to: string; ms: number };
  demo?: { label: string; to: string }[];
}

type Meta = Omit<Screen, 'components' | 'id'>;

export const flows = [
  { title: '(a) First setup', start: 'home-empty', description: 'Local folder → find server → pick share → pick remote folder → copy (US1, US2)' },
  { title: '(b) Change server', start: 'home-ready', description: 'Change the share → warning → folder reset → home asks for a folder (US2)' },
  { title: '(c) Date folders', start: 'pattern-from-home', description: 'Set Photos/{year}/{month} → preview → copy with date reading (US3)' },
];

// ---------------------------------------------------------------- sample data (no real hosts)
const NAS = 'NAS-Wohnzimmer';
const NAS_IP = '192.168.1.20';
const unc = (...parts: string[]) => '`\\\\' + parts.join('\\') + '`';
const LOCAL = 'Internal storage › DCIM › Camera · 1,248 files';

// ---------------------------------------------------------------- home step list (US2)
type StepState = 'ready' | 'attention' | 'notset' | 'blocked';
const ICON: Record<StepState, string> = { ready: '✅', attention: '⚠️', notset: '⚪', blocked: '🔒' };
const LABEL: Record<StepState, string> = { ready: 'Ready', attention: 'Needs attention', notset: 'Not set', blocked: 'Blocked' };

function step(n: number, title: string, state: StepState, detail: string, to: string): string {
  const content = row([text(ICON[state]), col([text(`**${n} · ${title}**  ·  _${LABEL[state]}_`), caption(detail)])]);
  return state === 'blocked' ? content : tap(content, to);
}

interface HomeOpts {
  local: [StepState, string];
  server: [StepState, string];
  remote: [StepState, string];
  copy: [StepState, string];
  copyTo?: string;
  lastOp?: string;
}

const home = (o: HomeOpts, ids: { local: string; server: string; remote: string }) =>
  surface(() =>
    col([
      appBar('SMBSync'),
      caption('Set up the steps in order. Each step needs the one before.'),
      step(1, 'Local folder', o.local[0], o.local[1], ids.local),
      text('│'),
      step(2, 'Server', o.server[0], o.server[1], ids.server),
      text('│'),
      step(3, 'Remote folder', o.remote[0], o.remote[1], ids.remote),
      text('│'),
      o.copy[0] === 'ready'
        ? col([text(`${ICON.ready} **4 · Copy**`), button('Copy now', o.copyTo ?? 'confirm-copy', 'primary')])
        : col([text(`${ICON[o.copy[0]]} **4 · Copy**  ·  _${LABEL[o.copy[0]]}_`), button('Copy now', '', 'primary', o.copy[1])]),
      ...(o.lastOp ? [divider(), card(text('**Last copy**'), caption(o.lastOp))] : []),
    ]),
  );

// ---------------------------------------------------------------- server form (US1, US2)
interface ServerOpts {
  host: string;
  share: string;
  user: string;
  password: boolean;
  back: string;
  findTo: string;
  chooseTo?: string;
  testTo?: string;
  saveTo?: string;
  status?: string;
}

const server = (o: ServerOpts) =>
  surface(() =>
    col([
      appBar('Server', o.back),
      row([field('Server address', o.host, `e.g. ${NAS_IP} or nas.local`), button('🔍 Find servers', o.findTo)]),
      row([
        field('Share', o.share, 'e.g. photos'),
        o.chooseTo ? button('Choose', o.chooseTo) : button('Choose', '', 'default', 'Enter server, user name and password to list shares'),
      ]),
      field('Domain (optional)', '', 'WORKGROUP'),
      field('User name', o.user),
      field('Password', o.password ? 'secret12' : '', '', true),
      ...(o.status ? [card(text(o.status))] : []),
      buttons(
        o.testTo ? button('Test connection', o.testTo) : button('Test connection', '', 'default', 'Fill in all fields first'),
        o.saveTo ? button('Save', o.saveTo, 'primary') : button('Save', '', 'primary', 'Fill in all fields first'),
      ),
    ]),
  );

// ---------------------------------------------------------------- discovery sheet (US1)
interface Found {
  name: string;
  ip: string;
  current?: boolean;
  to: string;
}
const NAS_FOUND = (to: string, current = false): Found => ({ name: NAS, ip: NAS_IP, current, to });
const PC_FOUND: Found = { name: 'DESKTOP-RONALD', ip: '192.168.1.35', to: 'server-host-pc' };
const PI_FOUND: Found = { name: '192.168.1.50', ip: '192.168.1.50', to: 'server-host-pc' };

const foundItem = (f: Found) =>
  tap(row([text('🖥️'), col([text(`**${f.name}**${f.current ? '  ·  `Current`' : ''}`), caption(f.ip)])]), f.to);

const sheet = (scanning: boolean, found: Found[], extra: string[], close: string) =>
  surface(() =>
    col([
      row([text('**Servers on this network**'), tap(text('✕'), close)], 'spaceBetween'),
      ...(scanning ? [caption(`🔄 Searching… ${found.length} found (stops after 10 s)`)] : [caption(`Search finished · ${found.length} found`)]),
      ...found.map(foundItem),
      ...extra,
    ]),
  );

// ---------------------------------------------------------------- share picker (US1)
const shareItem = (name: string, remark: string, to: string, current = false) =>
  tap(col([text(`${current ? '🔘' : '⚪'} **${name}**`), caption(remark)]), to);

const picker = (body: string[], cancel: string) =>
  surface(() => col([text(`**Shares on ${NAS}**`), ...body, buttons(button('Cancel', cancel, 'borderless'))]));

// ---------------------------------------------------------------- remote folder + pattern (US2, US3)
interface RemoteOpts {
  share: string;
  path: string[];
  folders: [string, string][];
  back: string;
  selectTo: string;
  pattern?: PatternOpts;
  patternToggle?: string;
}
interface PatternOpts {
  value: string;
  preview: string;
  error?: string;
  chips?: [string, string, string];
  typeTo?: { label: string; to: string };
  collapse?: string;
}

function patternSection(p: PatternOpts | undefined, toggle: string | undefined): string[] {
  if (!p) {
    return [tap(col([text('▸ **Sort into subfolders (optional)**'), caption('Off – the local folder structure is kept')]), toggle ?? '')];
  }
  const parts = [
    tap(text('▾ **Sort into subfolders (optional)**'), p.collapse ?? ''),
    field('Folder pattern', p.value, 'e.g. Photos/{year}/{month}'),
    caption('Use {year}, {month}, {day} – e.g. Photos/{year}/{month}'),
  ];
  if (p.chips) parts.push(row([button('+ {year}', p.chips[0]), button('+ {month}', p.chips[1]), button('+ {day}', p.chips[2])]));
  if (p.error) parts.push(card(text(`❗ ${p.error}`)));
  parts.push(caption(`Example: ${p.preview}`));
  if (p.value.includes('{')) {
    parts.push(caption('ℹ️ Files are placed directly into these folders; local subfolders are not kept. Photos use the date taken, videos the recording date, other files the last-modified date.'));
  }
  return parts;
}

const remote = (o: RemoteOpts) =>
  surface(() =>
    col([
      appBar('Remote folder', o.back),
      text(`Folders on ${unc(NAS, o.share)}`),
      caption(`📂 Current: ${unc(NAS, o.share, ...o.path)}${o.path.length === 0 ? ' (share root)' : ''}`),
      divider(),
      ...o.folders.map(([name, to]) => tap(text(`📁 ${name}`), to)),
      button('+ New folder', '', 'borderless', 'Unchanged from 001'),
      divider(),
      ...patternSection(o.pattern, o.patternToggle),
      divider(),
      o.pattern?.error ? button('Select this folder', '', 'primary', 'Fix the folder pattern first') : button('Select this folder', o.selectTo, 'primary'),
    ]),
  );

const dialog = (title: string, body: string, actions: string[]) =>
  surface(() => col([text(`**${title}**`), text(body), buttons(...actions)]));

// ---------------------------------------------------------------- copy (US3 additions)
const progress = (phase: string, detail: string, back: string) =>
  surface(() => col([appBar('Copying', back), text(`**${phase}**`), caption(detail), button('Cancel', back, 'borderless')]));

// ================================================================= screens
const defs: [string, Meta, () => Component[]][] = [];
const def = (id: string, meta: Meta, build: () => Component[]) => defs.push([id, meta, build]);

const HOME_IDS = { local: 'home-local', server: 'server-saved', remote: 'remote-handy' };
const READY_HOME: HomeOpts = {
  local: ['ready', LOCAL],
  server: ['ready', `${unc(NAS, 'photos')} · ronald`],
  remote: ['ready', unc(NAS, 'photos', 'Handy')],
  copy: ['ready', ''],
  lastOp: 'Yesterday 21:14 · 1,248 copied · 0 failed',
};

// ---------------- Home
def('home-empty', {
  group: 'Home', title: 'Home – nothing set up', refs: 'US2 · FR-009, FR-010, FR-011',
  note: 'First start. Steps are numbered 1–4 in a fixed order with a state icon each. Step 3 and Copy are locked and say why. Tap step 1.',
}, () => home({
  local: ['notset', 'Choose the folder to copy from'],
  server: ['notset', 'Set up the server to copy to'],
  remote: ['blocked', 'Set up a server first'],
  copy: ['blocked', 'Choose a local folder first'],
}, { local: 'home-local', server: 'server-empty', remote: '' }));

def('home-local', {
  group: 'Home', title: 'Home – local folder chosen', refs: 'US2 · FR-009, FR-011',
  note: 'The system folder picker (unchanged from 001) was used. Step 1 is ready; step 2 is next. Tap step 2.',
}, () => home({
  local: ['ready', LOCAL],
  server: ['notset', 'Set up the server to copy to'],
  remote: ['blocked', 'Set up a server first'],
  copy: ['blocked', 'Set up a server first'],
}, { local: 'home-local', server: 'server-empty', remote: '' }));

def('home-ready', {
  group: 'Home', title: 'Home – everything ready', refs: 'US2 · FR-009, FR-010',
  note: 'All steps ready. Step 3 shows the full target path. Starting point for flows (b) and (c).',
  demo: [
    { label: 'Flow (b): tap step 2 (Server)', to: 'server-saved' },
    { label: 'Flow (c): tap step 3 (Remote folder)', to: 'remote-handy' },
    { label: 'Simulate: phone goes offline', to: 'home-offline' },
  ],
}, () => home(READY_HOME, HOME_IDS));

def('home-offline', {
  group: 'Home', title: 'Home – offline', refs: 'US2 · FR-013',
  note: 'All set up, but no network: Copy is blocked and says why (existing 001 blocker shown in the new layout).',
  demo: [{ label: 'Simulate: back online', to: 'home-ready' }],
}, () => home({ ...READY_HOME, copy: ['attention', 'No network connection – connect to Wi-Fi'] }, HOME_IDS));

def('home-needs-folder', {
  group: 'Home', title: 'Home – remote folder needs selecting', refs: 'US2 scenario 4 · FR-012, FR-013',
  note: 'After the share changed, the old folder was reset. Step 3 asks for a folder on the new share; Copy is blocked with "Select a remote folder first". Tap step 3.',
}, () => home({
  local: ['ready', LOCAL],
  server: ['ready', `${unc(NAS, 'media')} · ronald`],
  remote: ['attention', `Select a folder on ${unc(NAS, 'media')}`],
  copy: ['blocked', 'Select a remote folder first'],
  lastOp: READY_HOME.lastOp,
}, { local: 'home-local', server: 'server-changed', remote: 'remote-media' }));

def('home-ready-media', {
  group: 'Home', title: 'Home – ready again (new share)', refs: 'US2 scenario 5',
  note: 'Folder on the new share selected; everything is ready again. End of flow (b).',
}, () => home({ ...READY_HOME, server: ['ready', `${unc(NAS, 'media')} · ronald`], remote: ['ready', unc(NAS, 'media', 'Handy-Backup')] }, { ...HOME_IDS, remote: 'remote-media' }));

def('home-pattern', {
  group: 'Home', title: 'Home – ready with folder pattern', refs: 'US3 · ui-contracts HomeScreen step 3',
  note: 'Step 3 also shows the pattern, so the user sees where files will go. Tap Copy now.',
}, () => home({ ...READY_HOME, remote: ['ready', `${unc(NAS, 'photos', 'Handy')}  →  Photos/{year}/{month}`], copyTo: 'confirm-copy-pattern' }, HOME_IDS));

// ---------------- Server setup
def('server-empty', {
  group: 'Server setup', title: 'Server – empty form', refs: 'US1 · FR-001, FR-007',
  note: 'New "Find servers" button next to the address. "Choose" (share list) is disabled until server, user name and password are filled. Manual entry still works. Tap Find servers.',
}, () => server({ host: '', share: '', user: '', password: false, back: 'home-local', findTo: 'sheet-scanning-1' }));

def('server-host', {
  group: 'Server setup', title: 'Server – address from search', refs: 'US1 scenario 3 · FR-004',
  note: 'Picking a found server filled in its address. Share stays empty. "Choose" still needs user name and password.',
  demo: [{ label: 'Simulate: type user name and password', to: 'server-creds' }],
}, () => server({ host: NAS_IP, share: '', user: '', password: false, back: 'home-local', findTo: 'sheet-found' }));

def('server-host-pc', {
  group: 'Server setup', title: 'Server – other server picked', refs: 'US1',
  note: 'Same as the NAS case, for the Windows PC. Use the NAS for the main flow.',
  demo: [{ label: 'Back to the NAS flow', to: 'server-host' }],
}, () => server({ host: '192.168.1.35', share: '', user: '', password: false, back: 'home-local', findTo: 'sheet-found' }));

def('server-creds', {
  group: 'Server setup', title: 'Server – credentials entered', refs: 'US1 scenario 6 · FR-004a',
  note: 'Now "Choose" is enabled. Tap it to load the share list.',
}, () => server({ host: NAS_IP, share: '', user: 'ronald', password: true, back: 'home-local', findTo: 'sheet-found', chooseTo: 'picker-loading' }));

def('server-share', {
  group: 'Server setup', title: 'Server – share chosen', refs: 'US1 scenario 6',
  note: 'The picked share is filled in. Test connection, then Save.',
}, () => server({ host: NAS_IP, share: 'photos', user: 'ronald', password: true, back: 'home-local', findTo: 'sheet-found', chooseTo: 'picker-loaded', testTo: 'server-tested', saveTo: 'remote-root' }));

def('server-tested', {
  group: 'Server setup', title: 'Server – connection tested', refs: '001 behavior',
  note: 'Test result as in 001. Save leads straight to choosing the remote folder (next step), instead of back home.',
}, () => server({ host: NAS_IP, share: 'photos', user: 'ronald', password: true, back: 'home-local', findTo: 'sheet-found', chooseTo: 'picker-loaded', testTo: 'server-tested', saveTo: 'remote-root', status: `✅ Connected to ${unc(NAS_IP, 'photos')} (SMB 3.1.1)` }));

def('server-saved', {
  group: 'Server setup', title: 'Server – edit saved server', refs: 'US2 · FR-012, FR-014',
  note: 'Opened from home step 2 with the saved values. Flow (b): tap Choose and pick another share.',
  demo: [{ label: 'Simulate: change only the password, then Save (no warning, FR-014)', to: 'home-ready' }],
}, () => server({ host: NAS_IP, share: 'photos', user: 'ronald', password: true, back: 'home-ready', findTo: 'sheet-found-current', chooseTo: 'picker-loaded-b', testTo: 'server-saved', saveTo: 'home-ready' }));

def('server-changed', {
  group: 'Server setup', title: 'Server – share changed', refs: 'US2 · FR-012',
  note: 'The share was changed from photos to media. Tap Save → warning.',
}, () => server({ host: NAS_IP, share: 'media', user: 'ronald', password: true, back: 'home-ready', findTo: 'sheet-found-current', chooseTo: 'picker-loaded-b', testTo: 'server-changed', saveTo: 'dialog-change-server' }));

def('dialog-change-server', {
  group: 'Server setup', title: 'Dialog – Change server?', refs: 'US2 scenario 2–3 · FR-012',
  note: 'Shown on Save when host or share changed and a remote folder was selected. Cancel keeps everything. "Change server" saves, resets the folder and – because the connection works – opens the folder picker for the new share.',
  overlayOf: 'server-changed',
  demo: [{ label: 'Simulate: connection not tested → goes home instead', to: 'home-needs-folder' }],
}, () => dialog('Change server?', `The selected remote folder ${unc(NAS, 'photos', 'Handy')} belongs to ${unc(NAS, 'photos')} and will be reset. You will need to select a folder again.`, [
  button('Cancel', 'server-changed', 'borderless'),
  button('Change server', 'remote-media', 'primary'),
]));

// ---------------- Discovery
const sheetMeta = (title: string, refs: string, note: string, extra: Partial<Meta> = {}): Meta => ({
  group: 'Server discovery', title, refs, note, overlayOf: 'server-empty', overlayKind: 'sheet', ...extra,
});

def('sheet-scanning-1', sheetMeta('Discovery – searching (1 found)', 'US1 scenario 1–2 · FR-003', 'The bottom sheet opens and searches. Results appear as soon as they are found. Stop ends the search early.', {
  autoNext: { to: 'sheet-scanning-2', ms: 1500 },
  demo: [
    { label: 'Simulate: nobody answers', to: 'sheet-empty' },
    { label: 'Simulate: phone not on Wi-Fi', to: 'sheet-no-network' },
  ],
}), () => sheet(true, [NAS_FOUND('server-host')], [buttons(button('Stop', 'sheet-found', 'borderless'))], 'server-empty'));

def('sheet-scanning-2', sheetMeta('Discovery – searching (2 found)', 'US1 · FR-002, FR-003', 'The list grows while searching (de-duplicated by address).', { autoNext: { to: 'sheet-found', ms: 2000 } }),
  () => sheet(true, [NAS_FOUND('server-host'), PC_FOUND], [buttons(button('Stop', 'sheet-found', 'borderless'))], 'server-empty'));

def('sheet-found', sheetMeta('Discovery – finished', 'US1 scenario 2–3 · SC-002', 'Finished after ≤ 10 s. A server without a name shows its address. Tap the NAS to use it.'),
  () => sheet(false, [NAS_FOUND('server-host'), PC_FOUND, PI_FOUND], [buttons(button('Scan again', 'sheet-scanning-1'))], 'server-empty'));

def('sheet-found-current', sheetMeta('Discovery – saved server marked', 'US1 scenario 5', 'When a server is already saved, it is marked "Current".', { overlayOf: 'server-saved' }),
  () => sheet(false, [NAS_FOUND('server-saved', true), PC_FOUND], [buttons(button('Scan again', 'sheet-found-current'))], 'server-saved'));

def('sheet-empty', sheetMeta('Discovery – nothing found', 'US1 scenario 4 · FR-005', 'No server answered. The user is told why this can happen and can enter the address manually.'),
  () => sheet(false, [], [
    text('No servers found. Some servers don\'t announce themselves – enter the address manually.'),
    buttons(button('Enter manually', 'server-empty', 'borderless'), button('Scan again', 'sheet-scanning-1')),
  ], 'server-empty'));

def('sheet-no-network', sheetMeta('Discovery – no local network', 'US1 · FR-008', 'On mobile data only, there is nothing to search.'),
  () => surface(() => col([
    row([text('**Servers on this network**'), tap(text('✕'), 'server-empty')], 'spaceBetween'),
    text('📶 Connect to Wi-Fi or a local network to find servers.'),
    buttons(button('Enter manually', 'server-empty', 'borderless'), button('Scan again', 'sheet-scanning-1')),
  ])));

// ---------------- Share list
const pickerMeta = (title: string, refs: string, note: string, extra: Partial<Meta> = {}): Meta => ({
  group: 'Share list', title, refs, note, overlayOf: 'server-creds', ...extra,
});

def('picker-loading', pickerMeta('Shares – loading', 'US1 scenario 6 · FR-004a', 'Loading the share list with the entered credentials.', {
  autoNext: { to: 'picker-loaded', ms: 1500 },
  demo: [
    { label: 'Simulate: user may see no shares', to: 'picker-empty' },
    { label: 'Simulate: server forbids listing', to: 'picker-denied' },
    { label: 'Simulate: wrong password', to: 'picker-auth' },
  ],
}), () => picker([caption('🔄 Loading shares…')], 'server-creds'));

def('picker-loaded', pickerMeta('Shares – list', 'US1 scenario 6 · FR-004a', 'Only normal shares are listed (no hidden `$` shares), sorted by name, with the server\'s description. Tap "photos".'),
  () => picker([
    shareItem('backup', 'Time Machine', 'server-share'),
    shareItem('media', 'Videos and music', 'server-share'),
    shareItem('photos', 'Family photos', 'server-share'),
  ], 'server-creds'));

def('picker-loaded-b', pickerMeta('Shares – list (current marked)', 'US2 flow', 'Flow (b): the saved share is marked. Tap "media" to change the share.', { overlayOf: 'server-saved' }),
  () => picker([
    shareItem('backup', 'Time Machine', 'server-changed'),
    shareItem('media', 'Videos and music', 'server-changed'),
    shareItem('photos', 'Family photos', 'server-saved', true),
  ], 'server-saved'));

def('picker-empty', pickerMeta('Shares – none available', 'US1 · FR-004a', 'Listing worked but this user sees no share.'),
  () => picker([text('No shares available for this user.')], 'server-creds'));

def('picker-denied', pickerMeta('Shares – listing not allowed', 'US1 scenario 7 · FR-004a', 'Some servers forbid listing. The user can still type the share name.'),
  () => picker([text('❗ This server does not allow listing shares – enter the share name.')], 'server-creds'));

def('picker-auth', pickerMeta('Shares – wrong password', 'US1 · FR-004a', 'Same error texts as the connection test.'),
  () => picker([text('❗ Sign-in failed – check user name and password.')], 'server-creds'));

// ---------------- Remote folder
const ROOT_FOLDERS: [string, string][] = [['2023', 'remote-root'], ['2024', 'remote-root'], ['Handy', 'remote-handy']];

def('remote-root', {
  group: 'Remote folder', title: 'Remote folder – share root', refs: 'US2 · FR-015',
  note: 'The header names server and share, so it is clear the folders belong to them. Tap "Handy".',
}, () => remote({ share: 'photos', path: [], folders: ROOT_FOLDERS, back: 'server-tested', selectTo: 'home-ready', patternToggle: 'pattern-root' }));

def('remote-handy', {
  group: 'Remote folder', title: 'Remote folder – subfolder', refs: 'US2 · FR-015',
  note: 'Select this folder → home is ready. Flow (c): open "Sort into subfolders".',
}, () => remote({ share: 'photos', path: ['Handy'], folders: [['.. (up)', 'remote-root']], back: 'home-ready', selectTo: 'home-ready', patternToggle: 'pattern-empty' }));

def('remote-media', {
  group: 'Remote folder', title: 'Remote folder – new share after reset', refs: 'US2 scenario 3',
  note: 'Opened right after "Change server". Going back without selecting leaves step 3 open on home.',
}, () => remote({ share: 'media', path: [], folders: [['Handy-Backup', 'remote-media-sub'], ['Videos', 'remote-media']], back: 'home-needs-folder', selectTo: 'home-ready-media' }));

def('remote-media-sub', {
  group: 'Remote folder', title: 'Remote folder – new share, subfolder', refs: 'US2 scenario 5',
  note: 'Select this folder to finish flow (b).',
}, () => remote({ share: 'media', path: ['Handy-Backup'], folders: [['.. (up)', 'remote-media']], back: 'home-needs-folder', selectTo: 'home-ready-media' }));

def('pattern-root', {
  group: 'Folder pattern', title: 'Pattern on share root', refs: 'US3',
  note: 'Same pattern editor on the share root; use the "Handy" folder for the flow.',
}, () => remote({ share: 'photos', path: [], folders: ROOT_FOLDERS, back: 'server-tested', selectTo: 'home-ready', pattern: { value: '', preview: `${unc(NAS, 'photos', 'IMG_4711.jpg')}`, chips: ['pattern-year', 'pattern-empty', 'pattern-empty'], collapse: 'remote-root' } }));

// ---------------- Folder pattern
const handyPattern = (p: PatternOpts, selectTo = 'dialog-pattern-changed') =>
  remote({ share: 'photos', path: ['Handy'], folders: [['.. (up)', 'remote-root']], back: 'home-ready', selectTo, pattern: { collapse: 'remote-handy', ...p } });

def('pattern-from-home', {
  group: 'Folder pattern', title: 'Start: home ready', refs: 'US3',
  note: 'Flow (c) starts on home. Tap step 3 (Remote folder), then "Sort into subfolders".',
}, () => home(READY_HOME, { ...HOME_IDS, remote: 'remote-handy' }));

def('pattern-empty', {
  group: 'Folder pattern', title: 'Pattern – opened, empty', refs: 'US3 · FR-016, FR-019',
  note: 'Empty pattern = files keep the local folder structure (as today). Chips insert a variable at the cursor. The preview uses the newest local photo.',
  demo: [{ label: 'Simulate: type "Photos/{year}/{month}"', to: 'pattern-loading' }, { label: 'Simulate: type "Photos/{hour}"', to: 'pattern-invalid' }],
}, () => handyPattern({ value: '', preview: unc(NAS, 'photos', 'Handy', 'IMG_4711.jpg'), chips: ['pattern-year', 'pattern-empty', 'pattern-empty'] }, 'home-ready'));

def('pattern-year', {
  group: 'Folder pattern', title: 'Pattern – {year} inserted', refs: 'US3 · FR-019',
  note: 'Chip inserted {year}; preview updated.',
  demo: [{ label: 'Simulate: type "Photos/{year}/{month}"', to: 'pattern-loading' }],
}, () => handyPattern({ value: '{year}', preview: unc(NAS, 'photos', 'Handy', '2025', 'IMG_4711.jpg'), chips: ['pattern-year', 'pattern-loading', 'pattern-year'] }));

def('pattern-loading', {
  group: 'Folder pattern', title: 'Pattern – preview reading date', refs: 'US3 · FR-019',
  note: 'The preview reads the photo date in the background; "…" meanwhile.',
  autoNext: { to: 'pattern-valid', ms: 1000 },
}, () => handyPattern({ value: 'Photos/{year}/{month}', preview: '…', chips: ['pattern-valid', 'pattern-valid', 'pattern-valid'] }));

def('pattern-valid', {
  group: 'Folder pattern', title: 'Pattern – valid with preview', refs: 'US3 scenario 1 · FR-019, FR-022',
  note: 'Full example target path. Note explains flattening and which date is used. Tap Select this folder.',
  demo: [{ label: 'Simulate: change to "Photos/{hour}"', to: 'pattern-invalid' }],
}, () => handyPattern({ value: 'Photos/{year}/{month}', preview: unc(NAS, 'photos', 'Handy', 'Photos', '2025', '03', 'IMG_4711.jpg'), chips: ['pattern-valid', 'pattern-valid', 'pattern-valid'] }));

def('pattern-invalid', {
  group: 'Folder pattern', title: 'Pattern – invalid', refs: 'US3 scenario 6 · FR-025',
  note: 'Unknown variable: the error names the problem and the allowed variables; Select is disabled.',
  demo: [{ label: 'Simulate: fix to "Photos/{year}/{month}"', to: 'pattern-loading' }],
}, () => handyPattern({ value: 'Photos/{hour}', preview: '–', error: 'Unknown variable {hour}. Use {year}, {month} or {day}.', chips: ['pattern-invalid', 'pattern-invalid', 'pattern-invalid'] }));

def('dialog-pattern-changed', {
  group: 'Folder pattern', title: 'Dialog – existing files not moved', refs: 'US3 scenario 7 · FR-024',
  note: 'Shown when the pattern changed and files were copied before.',
  overlayOf: 'pattern-valid',
}, () => dialog('Folder pattern changed', 'Files already on the server are not moved. The next copy uses the new folders.', [
  button('Cancel', 'pattern-valid', 'borderless'),
  button('OK', 'home-pattern', 'primary'),
]));

// ---------------- Copy
def('confirm-copy', {
  group: 'Copy', title: 'Copy – confirm (001)', refs: '001',
  note: 'Unchanged pre-flight confirmation.', overlayOf: 'home-ready',
}, () => dialog('Copy 1,248 files?', `3.2 GB to ${unc(NAS, 'photos', 'Handy')}`, [button('Cancel', 'home-ready', 'borderless'), button('Copy', 'progress-copy', 'primary')]));

def('progress-copy', {
  group: 'Copy', title: 'Copy – running (001)', refs: '001', note: 'Unchanged copy progress.', autoNext: { to: 'home-ready', ms: 2500 },
}, () => progress('Copying 412 / 1,248', 'IMG_4123.jpg · 38 MB/s', 'home-ready'));

def('confirm-copy-pattern', {
  group: 'Copy', title: 'Copy – confirm with pattern', refs: 'US3', note: 'Target line includes the pattern.', overlayOf: 'home-pattern',
}, () => dialog('Copy 1,248 files?', `3.2 GB to ${unc(NAS, 'photos', 'Handy')} → Photos/{year}/{month}`, [button('Cancel', 'home-pattern', 'borderless'), button('Copy', 'progress-dates', 'primary')]));

def('progress-dates', {
  group: 'Copy', title: 'Copy – reading photo dates', refs: 'US3 · R7',
  note: 'New preparing phase in pattern mode: dates are read before copying so folders and duplicates can be decided.', autoNext: { to: 'progress-copy-pattern', ms: 2000 },
}, () => progress('Reading photo dates… (412 / 1,248)', 'Preparing', 'home-pattern'));

def('progress-copy-pattern', {
  group: 'Copy', title: 'Copy – copying into date folders', refs: 'US3', note: 'Copy as before.', autoNext: { to: 'summary-pattern', ms: 2000 },
}, () => progress('Copying 37 / 1,248', `→ ${unc(NAS, 'photos', 'Handy', 'Photos', '2025', '03')}`, 'home-pattern'));

def('summary-pattern', {
  group: 'Copy', title: 'Copy – summary with new log entries', refs: 'US3 · FR-018, FR-020, FR-027',
  note: 'Summary shows created folders, date fallbacks and renamed clashes (new log actions). End of flow (c).',
}, () => surface(() => col([
  appBar('Copy finished', 'home-pattern'),
  text('**1,240 copied · 6 skipped · 2 renamed · 0 failed**'),
  caption('14 folders created'),
  divider(),
  text('**Log (excerpt)**'),
  caption('ℹ️ Folder created · Photos/2025/03'),
  caption('ℹ️ Folder created · Photos/2024/12'),
  caption('⚠️ Date fallback · Screenshot_0412.png · no date taken → used last-modified date'),
  caption('⚠️ Date fallback · scan.pdf · no date → "Unknown date"'),
  caption('⚠️ Renamed · Photos/2025/03/IMG_0001.jpg → IMG_0001_1.jpg (different file, same name)'),
  caption('ℹ️ Skipped · Photos/2025/03/IMG_0002.jpg · already on the server (same name and size)'),
  buttons(button('Done', 'home-pattern', 'primary')),
])));

export const screens: Screen[] = defs.map(([id, meta, build]) => ({ id, ...meta, components: build() }));

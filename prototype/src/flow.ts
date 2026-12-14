import '@a2ui/lit';
import { MessageProcessor } from '@a2ui/web_core';
import { basicCatalog, setMarkdownRenderer } from '@a2ui/web_core/catalogs/basic/v1';
import { renderMarkdown } from '@a2ui/markdown-it';
import { flows, screens, type Screen } from './screens';

setMarkdownRenderer(renderMarkdown);

const byId = new Map(screens.map((s) => [s.id, s]));
const surfaces = new Map<string, unknown>();

// Dead-link check: every action, overlay, auto-advance and demo target must be a screen.
for (const s of screens) {
  const targets = [
    ...s.components.map((c) => (c.action as { event?: { name?: string } } | undefined)?.event?.name),
    s.overlayOf,
    s.autoNext?.to,
    ...(s.demo ?? []).map((d) => d.to),
  ].filter((t): t is string => !!t);
  for (const t of targets) if (!byId.has(t)) console.error(`Screen ${s.id} links to unknown screen ${t}`);
}
let current: Screen | undefined;
let timer: number | undefined;
const history: string[] = [];

const processor = new MessageProcessor([basicCatalog], (action) => go(action.name));
processor.onSurfaceCreated((s) => surfaces.set(s.id, s));

for (const s of screens) {
  processor.processMessages([
    { version: '1.0', createSurface: { surfaceId: s.id, catalogId: basicCatalog.id } },
    { version: '1.0', updateDataModel: { surfaceId: s.id, path: '/', value: { off: false } } },
    { version: '1.0', updateComponents: { surfaceId: s.id, components: s.components } },
  ]);
}

function mount(layer: HTMLElement, surfaceId: string | undefined) {
  layer.replaceChildren();
  if (!surfaceId) return;
  const el = document.createElement('a2ui-surface') as HTMLElement & { surface: unknown };
  el.surface = surfaces.get(surfaceId);
  layer.appendChild(el);
}

function go(id: string) {
  const screen = byId.get(id);
  if (!screen) {
    console.warn('Unknown screen', id);
    return;
  }
  window.clearTimeout(timer);
  current = screen;
  history.push(id);
  location.hash = id;

  const base = document.getElementById('base')!;
  const overlay = document.getElementById('overlay')!;
  if (screen.overlayOf) {
    mount(base, screen.overlayOf);
    mount(overlay, screen.id);
    overlay.className = `layer active ${screen.overlayKind ?? 'dialog'}`;
    base.classList.add('dimmed');
  } else {
    mount(base, screen.id);
    mount(overlay, undefined);
    overlay.className = 'layer';
    base.classList.remove('dimmed');
  }
  if (screen.autoNext) timer = window.setTimeout(() => go(screen.autoNext!.to), screen.autoNext.ms);

  renderNotes(screen);
  renderNav();
}

function renderNotes(s: Screen) {
  const notes = document.getElementById('notes')!;
  const demo = (s.demo ?? [])
    .map((d) => `<button data-go="${d.to}">${d.label}</button>`)
    .join('');
  const auto = s.autoNext ? `<p class="auto">⏱ continues automatically after ${s.autoNext.ms / 1000} s</p>` : '';
  notes.innerHTML = `
    <h2>${s.title}</h2>
    <p class="ref">${s.refs}</p>
    <p>${s.note}</p>
    ${auto}
    ${demo ? `<h3>Demo actions</h3><div class="demo">${demo}</div>` : ''}
    <h3>Review</h3>
    <p class="hint">Note findings in <code>checklists/ui-prototype-review.md</code> under this screen id: <code>${s.id}</code></p>`;
  notes.querySelectorAll<HTMLButtonElement>('button[data-go]').forEach((b) => (b.onclick = () => go(b.dataset.go!)));
  document.getElementById('crumb')!.textContent = history.slice(-6).join(' → ');
}

function renderNav() {
  const nav = document.getElementById('nav')!;
  const flowHtml = flows
    .map((f) => `<li><button data-go="${f.start}">${f.title}</button><div class="flow-desc">${f.description}</div></li>`)
    .join('');
  const groups = [...new Set(screens.map((s) => s.group))];
  const list = groups
    .map(
      (g) =>
        `<h4>${g}</h4><ul>${screens
          .filter((s) => s.group === g)
          .map((s) => `<li><a href="#${s.id}" class="${s.id === current?.id ? 'current' : ''}" data-go="${s.id}">${s.title}</a></li>`)
          .join('')}</ul>`,
    )
    .join('');
  nav.innerHTML = `<h1>SMBSync 002<br><small>UX prototype</small></h1><h3>Review flows</h3><ol class="flows">${flowHtml}</ol><h3>All screens &amp; states</h3>${list}`;
  nav.querySelectorAll<HTMLElement>('[data-go]').forEach(
    (b) =>
      (b.onclick = (e) => {
        e.preventDefault();
        go(b.dataset.go!);
      }),
  );
}

window.addEventListener('hashchange', () => {
  const id = location.hash.slice(1);
  if (id !== current?.id && byId.has(id)) go(id);
});

go(location.hash.slice(1) && byId.has(location.hash.slice(1)) ? location.hash.slice(1) : flows[0].start);

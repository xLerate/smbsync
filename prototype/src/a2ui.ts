// Tiny builder that produces flat A2UI v1.0 component lists (basic catalog).
export type Component = { id: string; component: string; [key: string]: unknown };

let comps: Component[] = [];
let counter = 0;

function add(component: string, props: Record<string, unknown>): string {
  const id = `c${++counter}`;
  comps.push({ id, component, ...props });
  return id;
}

/**
 * Returns all components created since the previous surface (including ones built eagerly as
 * arguments before this call); the id returned by [build] becomes `root`.
 */
export function surface(build: () => string): Component[] {
  const rootId = build();
  const result = comps;
  comps = [];
  for (const c of result) {
    if (c.id === rootId) c.id = 'root';
    if (c.child === rootId) c.child = 'root';
    if (Array.isArray(c.children)) c.children = (c.children as string[]).map((x) => (x === rootId ? 'root' : x));
  }
  return result;
}

/** Text supports Markdown (bold, line breaks, `code`). */
export const text = (t: string) => add('Text', { text: t });
/** Captions render as plain text, so Markdown markers are stripped. */
export const caption = (t: string) =>
  add('Text', { text: t.replace(/`|\*\*/g, ''), variant: 'caption' });
export const divider = () => add('Divider', {});
export const col = (children: string[]) => add('Column', { children, align: 'stretch' });
export const row = (children: string[], justify = 'start') => add('Row', { children, justify, align: 'center' });
export const card = (...children: string[]) => add('Card', { child: children.length === 1 ? children[0] : col(children) });

/**
 * A button that navigates to screen [to]. With [disabledReason] it is shown as disabled
 * (the A2UI basic catalog has no static disabled flag) together with the reason.
 */
export function button(label: string, to: string, variant: 'default' | 'primary' | 'borderless' = 'default', disabledReason?: string): string {
  if (disabledReason) return col([text(`⛔ ${label} – _disabled_`), caption(disabledReason)]);
  return add('Button', { child: text(label), variant, action: { event: { name: to } } });
}

/** A whole tappable area (list item, step) that navigates to [to]. */
export const tap = (child: string, to: string) => add('Button', { child, variant: 'borderless', action: { event: { name: to } } });

export const field = (label: string, value: string, placeholder = '', obscured = false) =>
  add('TextField', { label, value, placeholder, variant: obscured ? 'obscured' : 'shortText' });

/** App bar with optional back target. */
export function appBar(title: string, back?: string): string {
  return back ? row([tap(text('←'), back), text(`**${title}**`)]) : row([text(`**${title}**`)]);
}

export const buttons = (...ids: string[]) => row(ids, 'end');

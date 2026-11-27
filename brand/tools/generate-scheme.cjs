// Generates the Vorsatz brand color scheme (brand/STYLEGUIDE.md §3.2, spec FR-UI-2 / D-45).
// Usage (from repo root):  npm install --no-save @material/material-color-utilities@0.3.0
//                          node brand/tools/generate-scheme.cjs > brand/tokens/scheme.json
// Method: SchemeFidelity from Violet #6A40A5 for all roles (primaryContainer == Violet);
//         tertiary roles from a SchemeFidelity of Amber #FFB547 (custom color; tertiaryContainer == Amber).
// The app's theme colors and the prototype's CSS tokens are copied from the output. Do not hand-edit them.
const m=require('@material/material-color-utilities');
const VIOLET=m.argbFromHex('#6A40A5'), AMBER=m.argbFromHex('#FFB547');
const roles={primary:'primary','on-primary':'onPrimary','primary-container':'primaryContainer','on-primary-container':'onPrimaryContainer',
 secondary:'secondary','on-secondary':'onSecondary','secondary-container':'secondaryContainer','on-secondary-container':'onSecondaryContainer',
 tertiary:'tertiary','on-tertiary':'onTertiary','tertiary-container':'tertiaryContainer','on-tertiary-container':'onTertiaryContainer',
 error:'error','error-container':'errorContainer','on-error-container':'onErrorContainer',
 surface:'surface','on-surface':'onSurface','on-surface-variant':'onSurfaceVariant',outline:'outline','outline-variant':'outlineVariant',
 'sc-lowest':'surfaceContainerLowest','sc-low':'surfaceContainerLow',sc:'surfaceContainer','sc-high':'surfaceContainerHigh','sc-highest':'surfaceContainerHighest',
 'inverse-surface':'inverseSurface','inverse-on-surface':'inverseOnSurface','inverse-primary':'inversePrimary'};
const fromAmber={tertiary:'primary','on-tertiary':'onPrimary','tertiary-container':'primaryContainer','on-tertiary-container':'onPrimaryContainer'};
const out={};
for (const dark of [false,true]){
  const v=new m.SchemeFidelity(m.Hct.fromInt(VIOLET),dark,0), a=new m.SchemeFidelity(m.Hct.fromInt(AMBER),dark,0);
  out[dark?'dark':'light']=Object.fromEntries(Object.entries(roles).map(([k,r])=>[k,m.hexFromArgb((fromAmber[k]?m.MaterialDynamicColors[fromAmber[k]].getArgb(a):m.MaterialDynamicColors[r].getArgb(v))).toUpperCase()]));
}
console.log(JSON.stringify(out,null,1));

export function makeViewerURL(value) {
  let u;
  try { u = new URL(value.trim()); } catch { throw new Error('请输入有效的 HTTPS 地址'); }
  if (u.protocol !== 'https:' || u.username || u.password || u.search || u.hash || !u.pathname.endsWith('/vnc.html')) {
    throw new Error('仅接受不含账号、参数或片段的 HTTPS vnc.html 地址');
  }
  u.searchParams.set('autoconnect','true');
  u.searchParams.set('view_only','true');
  u.searchParams.set('resize','scale');
  return u.href;
}

/* Iconos de línea (planos), los mismos del menú y de la app: reemplazan a los emojis en botones, avisos y reacciones. */
const P = {
  campana: '<path d="M6 17V11a6 6 0 0 1 12 0v6l2 2H4z"/><path d="M10 21.500h4"/>',
  calendario: '<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M16 3v4M8 3v4M3 10h18"/>',
  grupo: '<circle cx="9" cy="8" r="3.500"/><path d="M2.500 20c0-3.600 2.900-6 6.500-6s6.500 2.400 6.500 6"/><path d="M16 4.800a3.500 3.500 0 0 1 0 6.400M18.500 14.600c1.900.9 3 2.800 3 5.400"/>',
  play: '<path d="M7 4.500v15l12-7.500z" fill="currentColor"/>',
  tv: '<rect x="3" y="6" width="18" height="12" rx="2"/><path d="M8 3l4 3 4-3M9 21h6"/>',
  trofeo: '<path d="M7 4h10v6a5 5 0 0 1-10 0z"/><path d="M7 6H3.500c0 3 1.300 5 4 5M17 6h3.500c0 3-1.300 5-4 5M12 15v4M8 20.500h8"/>',
  nino: '<circle cx="12" cy="12" r="9"/><path d="M8.500 14.500c1 1.300 2.100 2 3.500 2s2.500-.7 3.500-2M9 10v.01M15 10v.01M12 3c1.800.6 2.300 2.300 1 3.500"/>',
  salir: '<path d="M14 4H6a1.500 1.500 0 0 0-1.500 1.500v13A1.500 1.500 0 0 0 6 20h8M10 12h11M17.500 8.500 21 12l-3.500 3.500"/>',
  correo: '<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M3.500 7l8.500 6 8.500-6"/>',
  corazon: '<path d="M12 20s-7.500-4.700-9.300-9.600C1.600 7.200 3.800 4.200 7 4.200c2 0 3.700 1.100 5 3 1.300-1.900 3-3 5-3 3.200 0 5.400 3 4.300 6.200C19.500 15.300 12 20 12 20z"/>',
  corazonL: '<path d="M12 20s-7.500-4.700-9.300-9.600C1.600 7.200 3.800 4.200 7 4.200c2 0 3.700 1.100 5 3 1.300-1.900 3-3 5-3 3.200 0 5.400 3 4.300 6.200C19.500 15.300 12 20 12 20z" fill="currentColor"/>',
  reloj: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3.500 2"/>',
  compartir: '<circle cx="18" cy="5" r="2.600"/><circle cx="6" cy="12" r="2.600"/><circle cx="18" cy="19" r="2.600"/><path d="M8.300 10.700l7.400-4.300M8.300 13.300l7.400 4.300"/>',
  bandera: '<path d="M5 21V4M5 4.500h12.500l-2.500 4 2.500 4H5"/>',
  cine: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M7 4v16M17 4v16M3 9h4M3 15h4M17 9h4M17 15h4"/>',
  bombillo: '<path d="M9 18h6M10 21h4M8.500 15.500A6.500 6.500 0 1 1 15.500 15.500c-.6.5-.5 1.200-.5 2.500H9c0-1.300.1-2-.5-2.500z"/>',
  brillo: '<path d="M12 3l1.900 5.600L19.500 10.500l-5.600 1.900L12 18l-1.900-5.600L4.500 10.500l5.600-1.900zM19 16v4M17 18h4"/>',
  celular: '<rect x="7" y="2.500" width="10" height="19" rx="2"/><path d="M11 18.500h2"/>',
  punto: '<circle cx="12" cy="12" r="5" fill="currentColor" stroke="none"/>',
  bajar: '<path d="M12 4v11M7.500 11 12 15.500 16.500 11M5 20h14"/>',
  subir: '<path d="M12 15.500V4.500M7.500 9 12 4.500 16.500 9M5 20h14"/>',
  lapiz: '<path d="M4 20l1-4.500L16.500 4 20 7.500 8.500 19zM14 6.500l3.500 3.500"/>',
  persona: '<circle cx="12" cy="8" r="4"/><path d="M4 20.500c0-4 3.500-6.500 8-6.500s8 2.500 8 6.500"/>',
  candado: '<rect x="5" y="11" width="14" height="9.500" rx="2"/><path d="M8 11V7.500a4 4 0 0 1 8 0V11"/>',
  // caras y gestos de las reacciones
  like: '<path d="M7 10.500V20H4a1 1 0 0 1-1-1v-7.500a1 1 0 0 1 1-1zM7 10.500 11 3c1.700 0 2.700 1.200 2.500 2.800L13 9.500h5.500a2 2 0 0 1 2 2.400l-1.300 6.500A2 2 0 0 1 17.200 20H7"/>',
  risa: '<circle cx="12" cy="12" r="9"/><path d="M7 13.500h10a5 5 0 0 1-10 0zM7.500 10l1.500-1.500 1.500 1.500M13.500 10 15 8.500l1.500 1.500"/>',
  wow: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="15.500" r="2"/><path d="M8.700 9.500v.01M15.300 9.500v.01" stroke-width="2.600"/>',
  triste: '<circle cx="12" cy="12" r="9"/><path d="M8.500 16.500c1-1.300 2.100-2 3.500-2s2.500.7 3.500 2"/><path d="M8.700 10v.01M15.300 10v.01" stroke-width="2.600"/>',
  enojo: '<circle cx="12" cy="12" r="9"/><path d="M8.500 16.500c1-1.300 2.100-2 3.500-2s2.500.7 3.500 2M7.500 8.500l3 1.500M16.500 8.500l-3 1.500"/>'
};
export const ic = (n, col) => `<svg class="i" viewBox="0 0 24 24" aria-hidden="true"${col ? ` style="color:${col}"` : ''}>${P[n] || ''}</svg>`;

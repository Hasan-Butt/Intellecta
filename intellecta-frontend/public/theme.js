// Sets the theme before first paint so the wrong one never flashes. Same rule as
// src/context/ThemeContext.jsx. A file, because the Content-Security-Policy in vercel.json
// blocks scripts written inside a page.
(function() {
  try {
    var saved = localStorage.getItem('intellecta_theme');
    var addressBar = { dark: '#121118', playful: '#FFF9F0' }[saved];
    document.documentElement.setAttribute('data-theme', addressBar ? saved : 'light');
    if (addressBar) {
      document.documentElement.classList.add(saved);
      document.querySelector('meta[name="theme-color"]').setAttribute('content', addressBar);
    }
  } catch (e) {}
})();

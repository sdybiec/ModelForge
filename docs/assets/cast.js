// Turns each <div class="mf-cast" data-cast="..."> into an asciinema player for that recording. The div's own
// content, a link, is what GitHub shows, since it runs no scripts.
document.querySelectorAll(".mf-cast[data-cast]").forEach(function (element) {
  var src = element.getAttribute("data-cast");
  element.textContent = "";
  AsciinemaPlayer.create(src, element, {
    theme: "modelforge",
    fit: "width",
    idleTimeLimit: 1.5,
    poster: element.getAttribute("data-poster") || "npt:0:8.5",
    terminalFontFamily: "'Roboto Mono', ui-monospace, SFMono-Regular, Menlo, Consolas, monospace",
  });
});

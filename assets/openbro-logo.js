/**
 * Interactive openbro logo widget (zero dependencies).
 * Usage: <div class="openbro-logo" data-size="48"></div>
 */
export function mountOpenBroLogo(container, size = 48, onClick = null) {
  container.style.position = "relative";
  container.style.display = "inline-flex";
  container.style.width = size + "px";
  container.style.height = size + "px";
  container.style.perspective = "280px";
  container.style.cursor = "pointer";

  const frame = document.createElement("span");
  frame.style.display = "flex";
  frame.style.width = "100%";
  frame.style.height = "100%";
  frame.style.overflow = "hidden";
  frame.style.borderRadius = Math.max(4, Math.round(size * 0.22)) + "px";
  frame.style.background = "#000";
  frame.style.transition = "transform 120ms ease-out, box-shadow 180ms ease";

  const img = document.createElement("img");
  img.src = "openbro://assets/openbro-logo.png";
  img.alt = "openbro logo";
  img.style.width = "100%";
  img.style.height = "100%";
  img.style.objectFit = "cover";
  img.style.transform = "scale(1.35)";

  frame.appendChild(img);
  container.appendChild(frame);

  container.addEventListener("mousemove", (ev) => {
    const r = container.getBoundingClientRect();
    const px = (ev.clientX - r.left) / r.width - 0.5;
    const py = (ev.clientY - r.top) / r.height - 0.5;
    frame.style.transform =
      "rotateX(" + (-py * 30).toFixed(1) + "deg) rotateY(" + (px * 30).toFixed(1) + "deg) scale(1.1)";
    frame.style.boxShadow = "0 0 18px rgba(255,36,36,0.7)";
  });

  container.addEventListener("mouseleave", () => {
    frame.style.transform = "rotateX(0deg) rotateY(0deg) scale(1)";
    frame.style.boxShadow = "none";
  });

  container.addEventListener("click", () => {
    frame.animate(
      [{ transform: "scale(0.92)" }, { transform: "scale(1.08)" }, { transform: "scale(1)" }],
      { duration: 280, easing: "cubic-bezier(0.16, 1, 0.3, 1)" }
    );
    if (typeof onClick === "function") onClick();
  });
}

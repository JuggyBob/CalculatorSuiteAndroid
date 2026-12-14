import { useEffect, useRef } from "react";

interface Props {
  base: string;
}

function Phone({ img, alt, className }: { img: string; alt: string; className?: string }) {
  return (
    <div className={"phone " + (className ?? "")}>
      <span className="side-btn power" />
      <span className="side-btn vol" />
      <span className="side-btn left" />
      <div className="phone-screen">
        <img src={img} alt={alt} />
      </div>
    </div>
  );
}

export default function HeroPhones({ base }: Props) {
  const tiltRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const el = tiltRef.current;
    if (!el) return;
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    let raf = 0;
    const onMove = (e: PointerEvent) => {
      cancelAnimationFrame(raf);
      raf = requestAnimationFrame(() => {
        const r = el.getBoundingClientRect();
        const x = (e.clientX - r.left) / Math.max(r.width, 1) - 0.5;
        const y = (e.clientY - r.top) / Math.max(r.height, 1) - 0.5;
        el.style.transform =
          "rotateY(" + (x * 7).toFixed(2) + "deg) rotateX(" + (-y * 6).toFixed(2) + "deg)";
      });
    };
    const onLeave = () => {
      el.style.transform = "rotateY(0deg) rotateX(0deg)";
    };
    window.addEventListener("pointermove", onMove);
    el.addEventListener("pointerleave", onLeave);
    return () => {
      window.removeEventListener("pointermove", onMove);
      el.removeEventListener("pointerleave", onLeave);
      cancelAnimationFrame(raf);
    };
  }, []);

  return (
    <div className="hero-phones" aria-label="CalcSuite screenshots in phone frames">
      <div className="phone-tilt" ref={tiltRef}>
        <Phone
          className="phone--back-left"
          img={base + "screenshots/03-calculus-graph.png"}
          alt=""
        />
        <Phone
          className="phone--back-right"
          img={base + "screenshots/10-explanation-accordion.png"}
          alt=""
        />
        <Phone
          className="phone--front"
          img={base + "screenshots/01-calculator.png"}
          alt="CalcSuite everyday calculator showing 123 + 456 = 579 with a live preview"
        />
      </div>
      <div className="float-chip chip-a">
        <span className="dot" />
        <span>
          34-digit exact arithmetic
          <small>BigDecimal &amp; BigInteger engines</small>
        </span>
      </div>
      <div className="float-chip chip-b">
        <span className="dot" />
        <span>
          Works fully offline
          <small>Nothing leaves your phone</small>
        </span>
      </div>
    </div>
  );
}
import { useCallback, useEffect, useRef, useState } from "react";

export interface Slide {
  img: string;
  alt: string;
  label: string;
  title: string;
  text: string;
}

interface Props {
  slides: Slide[];
}

export default function Gallery({ slides }: Props) {
  const [index, setIndex] = useState(0);
  const [switching, setSwitching] = useState(false);
  const [interacted, setInteracted] = useState(false);
  const timerRef = useRef<number | null>(null);

  const show = useCallback(
    (next: number) => {
      const wrapped = ((next % slides.length) + slides.length) % slides.length;
      setSwitching(true);
      window.setTimeout(() => {
        setIndex(wrapped);
        setSwitching(false);
      }, 180);
    },
    [slides.length],
  );

  useEffect(() => {
    if (interacted) return;
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    timerRef.current = window.setInterval(() => {
      if (!document.hidden) show(index + 1);
    }, 6500);
    return () => {
      if (timerRef.current) window.clearInterval(timerRef.current);
    };
  }, [index, interacted, show]);

  const slide = slides[index];
  return (
    <div className="showcase-grid">
      <div className="gallery-stage">
        <div className="phone gallery-phone">
          <span className="side-btn power" />
          <span className="side-btn vol" />
          <span className="side-btn left" />
          <div className="phone-screen">
            <div className={"gallery-frame" + (switching ? " switching" : "")}>
              <img src={slide.img} alt={slide.alt} />
            </div>
          </div>
        </div>
      </div>
      <div className="gallery-copy">
        <p className="kicker">Screenshots</p>
        <h3>{slide.title}</h3>
        <p>{slide.text}</p>
        <div className="gallery-btns" role="group" aria-label="Screenshot picker">
          {slides.map((s, i) => (
            <button
              key={s.label}
              type="button"
              className="gbtn"
              aria-pressed={i === index ? "true" : "false"}
              onClick={() => {
                setInteracted(true);
                show(i);
              }}
            >
              {s.label}
            </button>
          ))}
        </div>
        <div className="gallery-navdots" aria-hidden="true">
          {slides.map((s, i) => (
            <button
              key={s.label}
              type="button"
              tabIndex={-1}
              aria-pressed={i === index ? "true" : "false"}
              onClick={() => {
                setInteracted(true);
                show(i);
              }}
            />
          ))}
        </div>
        <p className="gallery-note">
          Real captures from the app (1080 × 2400), shown in device outlines. Pick a screen above.
        </p>
      </div>
    </div>
  );
}
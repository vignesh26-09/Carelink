import { useState, useEffect, useRef } from "react";

// CSS/JS adaptation of the requested FlipCard component. It flips on click
// and keyboard focus, while preserving a usable action on the back.
export default function FlipCard({
  front,
  back,
  label,
}: {
  front: React.ReactNode;
  back: React.ReactNode;
  label: string;
}) {
  const [flipped, setFlipped] = useState(false);
  const frontFace = useRef<HTMLDivElement>(null),
    backFace = useRef<HTMLDivElement>(null),
    interacted = useRef(false);
  useEffect(() => {
    if (interacted.current) {
      (flipped ? backFace.current : frontFace.current)
        ?.querySelector("button")
        ?.focus();
    }
  }, [flipped]);
  function flip(value: boolean) {
    interacted.current = true;
    setFlipped(value);
  }

  return (
    <article className={`flip-card ${flipped ? "is-flipped" : ""}`}>
      <div className="flip-card-inner">
        <div
          className="flip-card-face flip-card-front"
          ref={frontFace}
          inert={flipped}
          aria-hidden={flipped}
        >
          {front}
          <button
            className="card-flip-toggle"
            tabIndex={flipped ? -1 : 0}
            aria-label={`About this specialist: ${label}`}
            onClick={() => flip(true)}
          >
            About this specialist <span>↗</span>
          </button>
        </div>
        <div
          className="flip-card-face flip-card-back"
          ref={backFace}
          inert={!flipped}
          aria-hidden={!flipped}
        >
          {back}
          <button
            className="card-flip-toggle"
            tabIndex={flipped ? 0 : -1}
            onClick={() => flip(false)}
          >
            Back to profile <span>↩</span>
          </button>
        </div>
      </div>
    </article>
  );
}

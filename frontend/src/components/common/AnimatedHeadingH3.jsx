import { useEffect, useMemo, useRef, useState } from 'react';

export function AnimatedHeadingH3({
  text,
  children,
  className = '',
  staggerMs = 24,
  delayMs = 0,
  durationMs = 650,
  triggerOnView = true,
}) {
  const headingRef = useRef(null);
  const content = typeof text === 'string' ? text : typeof children === 'string' ? children : '';

  const [visible, setVisible] = useState(
    () => !triggerOnView || typeof IntersectionObserver === 'undefined'
  );

  useEffect(() => {
    if (!triggerOnView || visible || typeof IntersectionObserver === 'undefined') {
      return undefined;
    }
    const node = headingRef.current;
    if (!node) return undefined;

    const rafId = requestAnimationFrame(() => {
      const rect = node.getBoundingClientRect();
      if (rect.top < window.innerHeight - 20) {
        setVisible(true);
      }
    });

    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((entry) => entry.isIntersecting)) {
          setVisible(true);
          observer.disconnect();
        }
      },
      { threshold: 0.1, rootMargin: '0px 0px -40px 0px' }
    );
    observer.observe(node);
    return () => {
      cancelAnimationFrame(rafId);
      observer.disconnect();
    };
  }, [triggerOnView, visible]);

  const tokens = useMemo(() => {
    if (!content) return [];
    let letterCursor = 0;
    return content.split(/(\s+)/).map((segment, segmentIdx) => {
      if (/^\s+$/.test(segment)) {
        return { type: 'space', key: `space-${segmentIdx}`, value: segment };
      }
      const letters = Array.from(segment).map((char, charIdx) => {
        const index = letterCursor;
        letterCursor += 1;
        return {
          char,
          key: `char-${segmentIdx}-${charIdx}`,
          delay: delayMs + index * staggerMs,
        };
      });
      return { type: 'word', key: `word-${segmentIdx}`, letters };
    });
  }, [content, delayMs, staggerMs]);

  return (
    <h3
      ref={headingRef}
      aria-label={content || undefined}
      className={`text-xl sm:text-2xl lg:text-3xl font-bold tracking-tight transition-colors duration-300 ease-out ${className}`}
    >
      {content ? (
        <span aria-hidden="true">
          {tokens.map((token) =>
            token.type === 'space' ? (
              <span key={token.key}>{token.value}</span>
            ) : (
              <span key={token.key} className="inline-block whitespace-nowrap">
                {token.letters.map((letter) => (
                  <span
                    key={letter.key}
                    className={`inline-block ${
                      visible ? 'animate-letter-reveal' : 'letter-reveal-pending'
                    }`}
                    style={
                      visible
                        ? {
                            animationDelay: `${letter.delay}ms`,
                            animationDuration: `${durationMs}ms`,
                          }
                        : undefined
                    }
                  >
                    {letter.char}
                  </span>
                ))}
              </span>
            )
          )}
        </span>
      ) : (
        children
      )}
    </h3>
  );
}

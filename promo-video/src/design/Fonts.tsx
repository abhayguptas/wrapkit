import React, { useEffect, useState } from 'react';
import { continueRender, delayRender, staticFile } from 'remotion';

/**
 * Ensures local Plus Jakarta Sans, JetBrains Mono, and Noto Sans Devanagari fonts
 * finish loading cleanly inside headless Chrome before frame 0 renders.
 */
export const FontLoader: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [handle] = useState(() => delayRender('Loading WrapKit typography fonts'));
  const [ready, setReady] = useState(false);

  useEffect(() => {
    let cancelled = false;
    const link = document.createElement('link');
    link.rel = 'stylesheet';
    link.href = staticFile('fonts/fonts.css');
    link.onload = async () => {
      try {
        await document.fonts.ready;
      } finally {
        if (!cancelled) {
          setReady(true);
          continueRender(handle);
        }
      }
    };
    link.onerror = () => {
      if (!cancelled) {
        setReady(true);
        continueRender(handle);
      }
    };
    document.head.appendChild(link);
    return () => {
      cancelled = true;
    };
  }, [handle]);

  return (
    <div style={{ opacity: ready ? 1 : 0.999, width: '100%', height: '100%' }}>
      {children}
    </div>
  );
};

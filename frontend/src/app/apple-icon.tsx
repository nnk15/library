import { ImageResponse } from 'next/og';

export const size = {
  width: 180,
  height: 180,
};

export const contentType = 'image/png';

export default function AppleIcon() {
  return new ImageResponse(
    (
      <div
        style={{
          width: '100%',
          height: '100%',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          background: 'linear-gradient(135deg, #315C4C 0%, #19382C 100%)',
          borderRadius: '38px',
        }}
      >
        <svg width="136" height="136" viewBox="0 0 64 64">
          <path
            d="M31 23.5 C26 19.5 19.5 18.5 12.5 19.5 L12.5 44.5 C19.5 43.5 26 44.5 31 48.5 Z"
            fill="#FFFCF5"
          />
          <path
            d="M33 23.5 C38 19.5 44.5 18.5 51.5 19.5 L51.5 44.5 C44.5 43.5 38 44.5 33 48.5 Z"
            fill="#EFE8D8"
          />
          <path
            d="M40 15.5 L47 15.5 L47 32 L43.5 28.8 L40 32 Z"
            fill="#E8BE73"
          />
          <path
            d="M11 47.5 C18.5 46.5 26 48 32 51.5 C38 48 45.5 46.5 53 47.5"
            fill="none"
            stroke="#E8BE73"
            strokeWidth="2.4"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </svg>
      </div>
    ),
    { ...size },
  );
}

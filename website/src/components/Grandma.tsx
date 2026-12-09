/**
 * Hand-drawn editorial line art: a kind Thai grandmother pausing before a transfer.
 * Ink outline everywhere; only the blouse and slippers carry the accent blue.
 * The "pen" feel comes from a light turbulence displacement plus a few doubled strokes.
 */
const INK = "#1D1F24";
const BLUE = "#2F6BFF";
const AMBER = "#F5A524";

// Zig-zag border pattern for the pha sin (Thai tube skirt).
const zigzag = Array.from({ length: 17 }, (_, i) => `${i ? "L" : "M"}${151 + i * 6.3} ${i % 2 ? 449 : 455}`).join(" ");

export function Grandma({ label }: { label: string }) {
  return (
    <svg viewBox="100 24 286 506" role="img" aria-label={label} className="h-auto w-full">
      <defs>
        <filter id="pen" x="-5%" y="-5%" width="110%" height="110%">
          <feTurbulence type="fractalNoise" baseFrequency="0.035" numOctaves="2" seed="7" result="n" />
          <feDisplacementMap in="SourceGraphic" in2="n" scale="2.6" xChannelSelector="R" yChannelSelector="G" />
        </filter>
      </defs>

      {/* ground scribble, breathing with the float */}
      <g className="anim-breathe" stroke={INK} strokeWidth="2.2" strokeLinecap="round" fill="none" opacity="0.55">
        <path d="M112 506 C170 499 248 499 306 505" />
        <path d="M138 515 C190 510 236 510 282 514" />
        <path d="M172 523 C200 521 222 521 246 523" />
      </g>

      <g className="anim-float">
        <g filter="url(#pen)" stroke={INK} strokeWidth="2.8" strokeLinecap="round" strokeLinejoin="round" fill="none">
          {/* ---------- skirt (pha sin) ---------- */}
          <path d="M152 336 C147 380 144 428 146 472 L258 472 C259 428 257 380 252 336 Z" fill="#fff" />
          <path d="M150 352 C185 359 220 359 253 352" />
          <path d="M147 440 C185 444 220 444 257 440" />
          <path d="M147 462 C185 466 220 466 257 462" />
          <path d={zigzag} strokeWidth="2" />
          <path d="M180 364 C177 396 177 420 179 436" strokeWidth="2" />
          <path d="M226 364 C229 396 229 420 227 436" strokeWidth="2" />
          {/* side shading */}
          <g strokeWidth="1.7" opacity="0.7">
            <path d="M240 372 l10 -8 M240 386 l11 -9 M241 400 l11 -9 M242 414 l11 -9 M243 428 l10 -8" />
          </g>

          {/* ---------- feet + slippers ---------- */}
          <path d="M170 472 L169 484 M186 472 L187 484 M218 472 L217 484 M234 472 L235 484" />
          <path d="M146 492 C146 480 198 478 202 490 C202 499 148 501 146 492 Z" fill={BLUE} />
          <path d="M206 490 C208 478 260 480 260 492 C258 501 206 499 206 490 Z" fill={BLUE} />
          <path d="M160 485 C166 480 180 480 186 485 M222 485 C228 480 242 480 248 485" strokeWidth="2.2" />

          {/* ---------- blouse ---------- */}
          <path
            d="M182 200 C164 203 146 208 136 222 C128 260 138 300 148 342 C182 349 222 349 256 342 C264 300 274 260 266 222 C256 208 238 203 220 200 C212 212 190 212 182 200 Z"
            fill={BLUE}
          />
          {/* collar */}
          <path d="M182 200 C186 214 214 214 220 200" />
          <path d="M184 203 C174 210 176 220 190 215 M218 203 C228 210 226 220 212 215" strokeWidth="2.2" fill="#fff" />
          {/* buttons */}
          <circle cx="201" cy="240" r="3.2" fill="#fff" strokeWidth="2" />
          <circle cx="201" cy="268" r="3.2" fill="#fff" strokeWidth="2" />
          <circle cx="201" cy="296" r="3.2" fill="#fff" strokeWidth="2" />
          {/* blouse doodle shading */}
          <g strokeWidth="1.7" opacity="0.55">
            <path d="M150 300 l9 -9 M152 314 l10 -10 M155 328 l10 -10" />
            <path d="M236 232 l9 -9 M240 246 l10 -10" />
          </g>

          {/* ---------- left arm (her right): holds the phone ---------- */}
          <path d="M138 224 C122 246 116 274 120 298 L149 300 C147 280 149 258 154 242 Z" fill={BLUE} />
          <path d="M122 299 C126 318 146 322 166 308" fill="#fff" />
          <path d="M148 300 C152 304 158 303 163 296" />

          {/* ---------- head ---------- */}
          {/* bun */}
          <circle cx="201" cy="54" r="22" fill="#fff" />
          <path d="M190 52 C192 42 206 40 211 49 C215 58 205 66 198 60" strokeWidth="2" />
          <path d="M186 64 C182 56 183 46 188 40" strokeWidth="1.8" opacity="0.7" />
          {/* ears + earrings */}
          <path d="M152 126 C139 123 137 146 152 150" fill="#fff" />
          <path d="M250 126 C263 123 265 146 250 150" fill="#fff" />
          <circle cx="147" cy="156" r="3" fill="#fff" strokeWidth="2" />
          <circle cx="255" cy="156" r="3" fill="#fff" strokeWidth="2" />
          {/* neck */}
          <path d="M186 184 L184 204 M216 184 L218 204" />
          {/* face */}
          <path d="M152 118 C150 162 170 190 201 190 C232 190 252 162 250 118" fill="#fff" />
          {/* hair: short, grey (shown by hatching), swept to the bun */}
          <path
            d="M150 134 C140 96 166 70 201 70 C236 70 262 96 252 134 C248 116 238 104 224 100 C210 107 188 107 176 98 C162 106 154 118 150 134 Z"
            fill="#fff"
          />
          <g strokeWidth="1.7" opacity="0.65">
            <path d="M166 86 C178 78 192 76 202 77" />
            <path d="M206 76 C220 77 234 84 242 94" />
            <path d="M157 106 C161 96 168 89 176 85" />
            <path d="M228 90 C236 96 242 104 246 114" />
            <path d="M186 92 C194 88 206 88 214 92" />
          </g>
          {/* eyebrows: one raised — "hmm, wait…" */}
          <path d="M168 110 Q180 102 192 108" strokeWidth="2.4" />
          <path d="M210 112 Q222 108 233 113" strokeWidth="2.4" />
          {/* glasses */}
          <circle cx="180" cy="130" r="15" fill="#fff" strokeWidth="2.5" />
          <circle cx="222" cy="130" r="15" fill="#fff" strokeWidth="2.5" />
          <path d="M195 129 Q201 124 207 129" strokeWidth="2.3" />
          <path d="M165 128 L152 125 M237 128 L250 125" strokeWidth="2.3" />
          {/* eyes */}
          <circle cx="181" cy="131" r="2.6" fill={INK} stroke="none" />
          <circle cx="222" cy="131" r="2.6" fill={INK} stroke="none" />
          {/* smile lines + nose + mouth */}
          <path d="M160 140 l-4 4 M242 140 l4 4" strokeWidth="1.8" />
          <path d="M201 140 Q196 153 203 155" strokeWidth="2.3" />
          <path d="M190 166 Q201 173 212 166" strokeWidth="2.5" />
          {/* cheek hatching */}
          <g strokeWidth="1.6" opacity="0.6">
            <path d="M162 156 l6 -6 M168 158 l6 -6 M174 160 l6 -6" />
            <path d="M222 160 l6 -6 M228 158 l6 -6 M234 156 l6 -6" />
          </g>

          {/* ---------- right arm (her left): raised, palm out ---------- */}
          <path d="M262 216 C286 224 304 242 312 266 L290 278 C282 262 274 254 266 250 Z" fill={BLUE} />
          <path d="M291 278 C298 252 303 228 307 210" fill="none" />
          <path d="M311 266 C318 244 324 226 331 210" fill="none" />
          {/* hand */}
          <path
            d="M306 212 C302 202 300 194 302 186 C294 182 288 172 292 166 C296 162 302 168 307 178 L307 152 C307 145 315 145 315 152 L315 147 C315 140 323 140 323 147 L323 151 C323 144 331 144 331 151 L331 160 C331 154 338 154 338 160 L338 190 C338 200 336 206 332 212 Z"
            fill="#fff"
          />
          <path d="M315 152 L315 176 M323 151 L323 176 M331 160 L331 178" strokeWidth="2" />
          <path d="M312 194 Q321 188 331 193" strokeWidth="1.8" opacity="0.7" />
          {/* "pause" motion marks */}
          <path d="M350 158 q8 10 0 22" strokeWidth="2.4" />
          <path d="M360 150 q12 18 0 38" strokeWidth="2.4" />
          {/* hand-written question mark */}
          <path d="M350 92 C350 78 372 76 372 90 C372 100 361 101 361 112" strokeWidth="3" />
          <circle cx="361" cy="123" r="2.6" fill={INK} stroke="none" />
        </g>

        {/* ---------- the phone (no displacement: crisp UI) ---------- */}
        <g transform="rotate(-9 182 262)" strokeLinecap="round" strokeLinejoin="round">
          <rect x="150" y="206" width="66" height="114" rx="11" fill="#fff" stroke={INK} strokeWidth="2.8" />
          <rect x="157" y="218" width="52" height="90" rx="5" fill="#fff" stroke={INK} strokeWidth="1.6" />
          <path d="M175 212 h16" stroke={INK} strokeWidth="2.2" />
          {/* pulsing amber alert dot */}
          <circle cx="183" cy="246" r="11" fill={AMBER} className="anim-ping" />
          <circle cx="183" cy="246" r="11" fill={AMBER} stroke={INK} strokeWidth="1.8" />
          <path d="M183 240 v7" stroke={INK} strokeWidth="2.4" />
          <circle cx="183" cy="252" r="1.5" fill={INK} />
          <path d="M165 268 h36 M169 277 h28" stroke={INK} strokeWidth="2" />
          <rect x="164" y="287" width="38" height="12" rx="6" fill={BLUE} stroke={INK} strokeWidth="1.6" />
        </g>
        {/* fingers wrapped over the phone edge, drawn on top */}
        <g filter="url(#pen)" stroke={INK} strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" fill="#fff">
          <path d="M148 300 C140 296 140 284 148 280 C152 278 158 280 160 284" />
          <path d="M156 268 C150 266 147 274 152 278 L160 279" />
          <path d="M160 306 C154 310 158 318 166 314 L172 309" />
        </g>
      </g>
    </svg>
  );
}

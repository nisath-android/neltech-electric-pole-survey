/**
 * Lightweight self-contained QR Code (Byte mode, ECC Level L, Versions 1..14)
 * Renders crisp QR codes to <canvas> with zero external dependencies.
 */
(function (global) {
  'use strict';

  const EXP = new Uint8Array(512);
  const LOG = new Uint8Array(256);
  (function initGF() {
    let x = 1;
    for (let i = 0; i < 255; i++) {
      EXP[i] = x;
      LOG[x] = i;
      x <<= 1;
      if (x & 0x100) x ^= 0x11d;
    }
    for (let i = 255; i < 512; i++) EXP[i] = EXP[i - 255];
  })();

  function gfMul(a, b) {
    if (a === 0 || b === 0) return 0;
    return EXP[LOG[a] + LOG[b]];
  }

  function rsGeneratorPoly(deg) {
    let poly = [1];
    for (let i = 0; i < deg; i++) {
      const next = new Array(poly.length + 1).fill(0);
      const factor = EXP[i];
      for (let j = 0; j < poly.length; j++) {
        next[j] ^= poly[j];
        next[j + 1] ^= gfMul(poly[j], factor);
      }
      poly = next;
    }
    return poly;
  }

  function rsEncode(data, ecCount) {
    const gen = rsGeneratorPoly(ecCount);
    const res = new Uint8Array(data.length + ecCount);
    res.set(data);
    for (let i = 0; i < data.length; i++) {
      const coef = res[i];
      if (coef !== 0) {
        for (let j = 0; j < gen.length; j++) {
          res[i + j] ^= gfMul(gen[j], coef);
        }
      }
    }
    return res.slice(data.length);
  }

  // [version, totalDataCodewords, ecPerBlock, [[numBlocks, dataCwPerBlock], ...], alignmentPositions]
  const VERSIONS = [
    null,
    [1, 19, 7, [[1, 19]], []],
    [2, 34, 10, [[1, 34]], [6, 18]],
    [3, 55, 15, [[1, 55]], [6, 22]],
    [4, 80, 20, [[1, 80]], [6, 26]],
    [5, 108, 26, [[1, 108]], [6, 30]],
    [6, 136, 18, [[2, 68]], [6, 34]],
    [7, 156, 20, [[2, 78]], [6, 22, 38]],
    [8, 194, 24, [[2, 97]], [6, 24, 42]],
    [9, 232, 30, [[2, 116]], [6, 26, 46]],
    [10, 274, 18, [[2, 68], [2, 69]], [6, 28, 50]],
    [11, 324, 20, [[4, 81]], [6, 30, 54]],
    [12, 370, 24, [[2, 92], [2, 93]], [6, 32, 58]],
    [13, 428, 26, [[4, 107]], [6, 34, 62]],
    [14, 461, 30, [[3, 115], [1, 116]], [6, 26, 46, 66]]
  ];

  function encodeData(bytes) {
    let ver = 1;
    for (; ver < VERSIONS.length; ver++) {
      const cap = VERSIONS[ver][1];
      const hdrBits = ver < 10 ? 12 : 20;
      const availBytes = Math.floor((cap * 8 - hdrBits - 4) / 8);
      if (bytes.length <= availBytes) break;
    }
    if (ver >= VERSIONS.length) {
      ver = VERSIONS.length - 1;
      const cap = VERSIONS[ver][1];
      bytes = bytes.slice(0, Math.floor((cap * 8 - 24) / 8));
    }
    const [, totalDataCw, ecPerBlock, blocksSpec, alignPos] = VERSIONS[ver];
    const bits = [];
    const pushBits = (val, len) => {
      for (let i = len - 1; i >= 0; i--) bits.push((val >> i) & 1);
    };
    pushBits(0b0100, 4); // Byte mode
    pushBits(bytes.length, ver < 10 ? 8 : 16);
    for (let i = 0; i < bytes.length; i++) pushBits(bytes[i], 8);
    const maxBits = totalDataCw * 8;
    for (let i = 0; i < 4 && bits.length < maxBits; i++) bits.push(0);
    while (bits.length % 8 !== 0) bits.push(0);
    let padIdx = 0;
    while (bits.length < maxBits) {
      pushBits(padIdx % 2 === 0 ? 0xec : 0x11, 8);
      padIdx++;
    }
    const dataCw = new Uint8Array(totalDataCw);
    for (let i = 0; i < totalDataCw; i++) {
      let b = 0;
      for (let j = 0; j < 8; j++) b = (b << 1) | bits[i * 8 + j];
      dataCw[i] = b;
    }

    const dataBlocks = [];
    const ecBlocks = [];
    let offset = 0;
    for (const [count, len] of blocksSpec) {
      for (let i = 0; i < count; i++) {
        const block = dataCw.slice(offset, offset + len);
        offset += len;
        dataBlocks.push(block);
        ecBlocks.push(rsEncode(block, ecPerBlock));
      }
    }

    const finalBits = [];
    const maxDataLen = Math.max(...dataBlocks.map(b => b.length));
    for (let i = 0; i < maxDataLen; i++) {
      for (const b of dataBlocks) {
        if (i < b.length) for (let k = 7; k >= 0; k--) finalBits.push((b[i] >> k) & 1);
      }
    }
    for (let i = 0; i < ecPerBlock; i++) {
      for (const e of ecBlocks) {
        for (let k = 7; k >= 0; k--) finalBits.push((e[i] >> k) & 1);
      }
    }

    return { ver, alignPos, bits: finalBits };
  }

  function makeMatrix(ver, alignPos, bits) {
    const size = ver * 4 + 17;
    const mod = Array.from({ length: size }, () => new Int8Array(size).fill(-1));
    const reserved = Array.from({ length: size }, () => new Uint8Array(size));

    const setFinder = (r, c) => {
      for (let dr = -1; dr <= 7; dr++) {
        for (let dc = -1; dc <= 7; dc++) {
          const rr = r + dr, cc = c + dc;
          if (rr < 0 || rr >= size || cc < 0 || cc >= size) continue;
          const on = (dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6) &&
            (dr === 0 || dr === 6 || dc === 0 || dc === 6 || (dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4));
          mod[rr][cc] = on ? 1 : 0;
          reserved[rr][cc] = 1;
        }
      }
    };
    setFinder(0, 0);
    setFinder(0, size - 7);
    setFinder(size - 7, 0);

    for (let i = 8; i < size - 8; i++) {
      const bit = i % 2 === 0 ? 1 : 0;
      mod[6][i] = bit; reserved[6][i] = 1;
      mod[i][6] = bit; reserved[i][6] = 1;
    }

    for (const r of alignPos) {
      for (const c of alignPos) {
        if (reserved[r][c]) continue;
        for (let dr = -2; dr <= 2; dr++) {
          for (let dc = -2; dc <= 2; dc++) {
            const on = Math.max(Math.abs(dr), Math.abs(dc)) === 2 || (dr === 0 && dc === 0);
            mod[r + dr][c + dc] = on ? 1 : 0;
            reserved[r + dr][c + dc] = 1;
          }
        }
      }
    }

    mod[size - 8][8] = 1;
    reserved[size - 8][8] = 1;

    // Reserve format info
    for (let i = 0; i < 9; i++) {
      if (i !== 6) {
        reserved[8][i] = 1;
        reserved[i][8] = 1;
      }
    }
    for (let i = 0; i < 8; i++) {
      reserved[8][size - 1 - i] = 1;
      reserved[size - 1 - i][8] = 1;
    }
    if (ver >= 7) {
      for (let r = 0; r < 6; r++) {
        for (let c = 0; c < 3; c++) {
          reserved[r][size - 11 + c] = 1;
          reserved[size - 11 + c][r] = 1;
        }
      }
      // Version info (BCH 18-bit)
      let vBits = ver << 12;
      for (let i = 5; i >= 0; i--) {
        if ((vBits >> (i + 12)) & 1) vBits ^= 0x1f25 << i;
      }
      const verInfo = (ver << 12) | vBits;
      for (let i = 0; i < 18; i++) {
        const b = (verInfo >> i) & 1;
        const r = Math.floor(i / 3), c = size - 11 + (i % 3);
        mod[r][c] = b;
        mod[c][r] = b;
      }
    }

    // Place data bits (mask 0: (r + c) % 2 === 0)
    let bitIdx = 0;
    let up = true;
    for (let col = size - 1; col > 0; col -= 2) {
      if (col === 6) col--;
      for (let step = 0; step < size; step++) {
        const r = up ? size - 1 - step : step;
        for (let dc = 0; dc < 2; dc++) {
          const c = col - dc;
          if (!reserved[r][c]) {
            let b = bitIdx < bits.length ? bits[bitIdx++] : 0;
            if ((r + c) % 2 === 0) b ^= 1;
            mod[r][c] = b;
          }
        }
      }
      up = !up;
    }

    // Format info for ECC L (01) + Mask 0 (000) -> 0b01000 -> BCH+mask = 0x77c4 (15 bits)
    // ISO 18004: bit 14 (MSB) at (8,0) & (size-1,8); bit 0 (LSB) at (8,size-1) & (0,8)
    const fmt = 0x77c4;
    for (let i = 0; i < 15; i++) {
      const b = (fmt >> i) & 1;
      if (i < 8) mod[8][size - 1 - i] = b;
      else if (i < 9) mod[8][7] = b;
      else mod[8][14 - i] = b;

      if (i < 6) mod[i][8] = b;
      else if (i < 8) mod[i + 1][8] = b;
      else mod[size - 15 + i][8] = b;
    }
    return mod;
  }

  function createQrMatrix(text) {
    const utf8 = new TextEncoder().encode(String(text || ''));
    const { ver, alignPos, bits } = encodeData(utf8);
    return makeMatrix(ver, alignPos, bits);
  }

  function renderQrCanvas(canvas, text, sizePx = 220) {
    if (!canvas) return;
    const mat = createQrMatrix(text);
    const n = mat.length;
    const quiet = 3;
    const scale = Math.max(2, Math.floor(sizePx / (n + quiet * 2)));
    const total = (n + quiet * 2) * scale;
    canvas.width = total;
    canvas.height = total;
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = '#ffffff';
    ctx.fillRect(0, 0, total, total);
    ctx.fillStyle = '#183129';
    for (let r = 0; r < n; r++) {
      for (let c = 0; c < n; c++) {
        if (mat[r][c] === 1) {
          ctx.fillRect((c + quiet) * scale, (r + quiet) * scale, scale, scale);
        }
      }
    }
    return canvas;
  }

  global.createQrMatrix = createQrMatrix;
  global.renderQrCanvas = renderQrCanvas;
})(typeof window !== 'undefined' ? window : globalThis);

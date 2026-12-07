export function wrapQuoteCardText(text: string, fits: (line: string) => boolean): string[] {
  return text.split(/\r?\n/).flatMap((paragraph) => {
    const lines: string[] = [];
    let line = '';
    for (const word of paragraph.trim().split(/\s+/)) {
      const candidate = line ? `${line} ${word}` : word;
      if (fits(candidate)) {
        line = candidate;
        continue;
      }
      if (line) lines.push(line);
      line = '';
      for (const character of word) {
        if (line && !fits(line + character)) {
          lines.push(line);
          line = '';
        }
        line += character;
      }
    }
    lines.push(line);
    return lines;
  });
}

export async function renderQuoteCard(quote: string, book: string, author: string) {
  await document.fonts?.ready;
  const canvas = document.createElement('canvas');
  const context = canvas.getContext('2d');
  if (!context) throw new Error('Canvas unavailable');

  const width = 1_080;
  const margin = 112;
  const quoteFont = 'italic 48px Georgia, serif';
  const bookFont = 'bold 34px Georgia, serif';
  const authorFont = '29px system-ui, sans-serif';
  const fits = (line: string) => context.measureText(line).width <= width - margin * 2;
  context.font = quoteFont;
  const quoteLines = wrapQuoteCardText(quote.trim(), fits);
  context.font = bookFont;
  const bookLines = wrapQuoteCardText(book, fits);
  context.font = authorFont;
  const authorLines = wrapQuoteCardText(author, fits);
  const height = Math.max(660, 332 + quoteLines.length * 66 + bookLines.length * 45 + authorLines.length * 42);
  canvas.width = width;
  canvas.height = height;

  context.fillStyle = '#224b3d';
  context.fillRect(0, 0, width, height);
  context.fillStyle = '#fcf3df';
  context.fillRect(28, 28, width - 56, height - 56);
  context.strokeStyle = '#c09e64';
  context.lineWidth = 2;
  context.strokeRect(48, 48, width - 96, height - 96);
  context.fillStyle = '#bd9153';
  context.font = '144px Georgia, serif';
  context.textBaseline = 'top';
  context.fillText('“', margin - 5, 65);

  context.fillStyle = '#27362a';
  context.font = quoteFont;
  let top = 174;
  for (const line of quoteLines) {
    context.fillText(line, margin, top);
    top += 66;
  }
  top += 31;
  context.fillStyle = '#a7773c';
  context.fillRect(margin, top, 76, 3);
  top += 29;
  context.fillStyle = '#274f3b';
  context.font = bookFont;
  for (const line of bookLines) {
    context.fillText(line, margin, top);
    top += 45;
  }
  context.font = authorFont;
  for (const line of authorLines) {
    context.fillText(line, margin, top);
    top += 42;
  }
  const blob = await new Promise<Blob>((resolve, reject) => {
    canvas.toBlob((blob) => blob ? resolve(blob) : reject(new Error('PNG unavailable')), 'image/png');
  });
  return { blob, width, height };
}

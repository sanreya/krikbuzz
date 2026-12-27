import { deflateSync } from 'node:zlib'
import { writeFileSync } from 'node:fs'
function crc32(bytes) {
  let crc = 0xffffffff
  for (const byte of bytes) {
    crc ^= byte
    for (let k = 0; k < 8; k++) crc = (crc >>> 1) ^ ((crc & 1) ? 0xedb88320 : 0)
  }
  return (crc ^ 0xffffffff) >>> 0
}
function chunk(type, data) {
  const tag = Buffer.from(type)
  const length = Buffer.alloc(4)
  length.writeUInt32BE(data.length)
  const crc = Buffer.alloc(4)
  crc.writeUInt32BE(crc32(Buffer.concat([tag, data])))
  return Buffer.concat([length, tag, data, crc])
}
for (const size of [192, 512]) {
  const pixels = Buffer.alloc(size * (size * 4 + 1))
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
    const dx = (x / size - .5) * 2
    const dy = (y / size - .5) * 2
    const radius = Math.hypot(dx, dy)
    const seam = Math.abs(dx * .75 + dy * .55) < .035
    const stitch = Math.abs(dx * .75 + dy * .55) < .13 && Math.abs(((dy - dx * .6 + 2) * 12) % 1 - .5) < .13
    const color = radius < .66 ? (seam || stitch ? [11, 16, 14] : [184, 243, 107]) : [11, 16, 14]
    const offset = y * (size * 4 + 1) + 1 + x * 4
    pixels.set([...color, 255], offset)
  }
  const header = Buffer.alloc(13)
  header.writeUInt32BE(size, 0)
  header.writeUInt32BE(size, 4)
  header[8] = 8
  header[9] = 6
  writeFileSync(new URL('../public/icon-' + size + '.png', import.meta.url), Buffer.concat([
    Buffer.from([137,80,78,71,13,10,26,10]), chunk('IHDR', header), chunk('IDAT', deflateSync(pixels)), chunk('IEND', Buffer.alloc(0))
  ]))
}

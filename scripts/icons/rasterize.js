const fs = require('fs');
const { Resvg } = require('@resvg/resvg-js');

const [, , input, output, width] = process.argv;
if (!input || !output || !width) {
  console.error('usage: node rasterize.js <input.svg> <output.png> <width>');
  process.exit(1);
}

const svg = fs.readFileSync(input, 'utf8');
const resvg = new Resvg(svg, {
  fitTo: { mode: 'width', value: Number(width) },
});
fs.writeFileSync(output, resvg.render().asPng());

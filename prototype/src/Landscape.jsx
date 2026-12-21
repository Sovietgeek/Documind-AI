import React, { useEffect, useRef } from "react";

// Layered ridgelines drawn once, with deterministic grain.
export default function Landscape() {
  const ref = useRef(null);
  useEffect(() => {
    const ctx = ref.current.getContext("2d");
    let seed = 57;
    const random = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
    ctx.clearRect(0, 0, 1400, 430);
    const sky = ctx.createLinearGradient(0, 0, 0, 350);
    sky.addColorStop(0, "#e9e6ff");
    sky.addColorStop(0.75, "#ffebdf");
    ctx.fillStyle = sky;
    ctx.fillRect(0, 0, 1400, 430);
    ctx.fillStyle = "#ffb17c";
    ctx.beginPath();
    ctx.arc(941, 153, 68, 0, 2 * Math.PI);
    ctx.fill();
    function pine(x, y, h) {
      ctx.beginPath();
      ctx.moveTo(x, y - h);
      for (const side of [1, -1]) {
        ctx.moveTo(x, y - h);
        for (let i = 1; i <= 22; i++) {
          const width = h * (i / 140) * (0.6 + random() * 0.5);
          ctx.lineTo(x + side * width, y - h + (h * i) / 22);
          ctx.lineTo(x + side * width * 0.4, y - h + (h * i) / 22);
        }
        ctx.lineTo(x, y + 2);
      }
      ctx.fill();
    }
    const layers = [
      [
        "#d2c4f0",
        [
          310, 295, 243, 262, 179, 235, 128, 216, 175, 233, 195, 120, 162, 127,
          83,
        ],
      ],
      [
        "#ab9bdd",
        [
          325, 317, 283, 269, 206, 244, 188, 238, 252, 286, 227, 210, 159, 181,
          120,
        ],
      ],
      [
        "#8f82ca",
        [
          349, 365, 294, 325, 302, 269, 250, 288, 318, 275, 239, 217, 227, 168,
          157,
        ],
      ],
      [
        "#655ba7",
        [
          382, 360, 377, 345, 315, 297, 313, 352, 343, 329, 274, 263, 235, 238,
          214,
        ],
      ],
      [
        "#39366f",
        [
          430, 423, 402, 390, 360, 341, 368, 399, 391, 368, 345, 341, 288, 268,
          232,
        ],
      ],
    ];
    layers.forEach(([color, points], layer) => {
      ctx.fillStyle = color;
      let noise = 0;
      for (let x = 0; x < 1400; x++) {
        const i = Math.floor(x / 100);
        noise = noise * 0.96 + (random() - 0.5) * 4;
        const y =
          points[i] + ((points[i + 1] - points[i]) * (x % 100)) / 100 + noise;
        ctx.fillRect(x, y, 1.5, 430 - y);
        if (layer > 1 && random() < 0.25)
          pine(x, y + 4, (layer - 1) ** 2 * (2 + random() * 4));
      }
    });
    for (const x of [1150, 1210, 1260, 1310, 1345, 1390])
      pine(x, 310, 100 + random() * 136);
    for (let i = 0; i < 75000; i++) {
      ctx.fillStyle = random() > 0.5 ? "#fff2" : "#3824590f";
      ctx.fillRect(random() * 1400, random() * 430, 2, 2);
    }
    ctx.strokeStyle = "#504671";
    ctx.lineWidth = 3;
    for (const [x, y] of [
      [758, 92],
      [816, 62],
      [722, 60],
      [791, 116],
    ]) {
      ctx.beginPath();
      ctx.moveTo(x - 12, y - 3);
      ctx.quadraticCurveTo(x - 4, y - 4, x, y + 4);
      ctx.quadraticCurveTo(x + 2, y - 5, x + 12, y - 7);
      ctx.stroke();
    }
  }, []);
  return (
    <canvas
      className="landscape"
      ref={ref}
      width="1400"
      height="430"
      aria-hidden="true"
    />
  );
}

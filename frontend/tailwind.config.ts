import type { Config } from "tailwindcss";

const config: Config = {
  content: [
    "./src/pages/**/*.{js,ts,jsx,tsx,mdx}",
    "./src/components/**/*.{js,ts,jsx,tsx,mdx}",
    "./src/app/**/*.{js,ts,jsx,tsx,mdx}",
  ],
  theme: {
    screens: {
      xs: "320px",
      sm: "375px",
      md: "768px",
      lg: "1024px",
      xl: "1440px",
      "2xl": "1536px",
    },
    extend: {
      colors: {
        brand: {
          50: "#faf7f2",
          100: "#f3ecdf",
          200: "#e6d7be",
          300: "#d5bc93",
          400: "#c39b66",
          500: "#b58347",
          600: "#9f6c39",
          700: "#845530",
          800: "#6d462d",
          900: "#5a3b28",
          950: "#301e14",
        },
        ink: {
          DEFAULT: "#111315",
          muted: "#525866",
          subtle: "#868c98",
        },
        surface: {
          DEFAULT: "#ffffff",
          muted: "#f7f7f8",
          border: "#e5e7eb",
        },
      },
      fontFamily: {
        sans: ["var(--font-plus-jakarta)", "system-ui", "sans-serif"],
        serif: ["var(--font-playfair)", "Georgia", "serif"],
      },
      boxShadow: {
        soft: "0 4px 20px -2px rgba(17, 19, 21, 0.06)",
        card: "0 1px 3px rgba(17, 19, 21, 0.06), 0 8px 24px rgba(17, 19, 21, 0.04)",
      },
    },
  },
  plugins: [],
};

export default config;

export default {
  content: ["./index.html", "./src/**/*.{ts,tsx}"],
  theme: {
    extend: {
      colors: {
        slateBg: "#0B1220",
        slatePanel: "#0F172A",
        slateCard: "#152238",
      },
      fontFamily: {
        sans: ["Cairo", "IBM Plex Sans Arabic", "system-ui", "sans-serif"],
        mono: ["IBM Plex Mono", "ui-monospace", "monospace"],
      },
    },
  },
  plugins: [],
};

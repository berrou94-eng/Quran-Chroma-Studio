export default {
  build: { rollupOptions: { input: ["index.html", "page.html"], external: ["@napi-rs/canvas", /^node:/] } }
};

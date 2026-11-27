export default {
  build: { rollupOptions: { external: ["@napi-rs/canvas", /^node:/] } }
};

config.devServer = config.devServer || {};
config.devServer.host = "127.0.0.1";
config.devServer.port = 8081;
config.devServer.headers = Object.assign({}, config.devServer.headers, {
    "Cross-Origin-Opener-Policy": "same-origin",
    "Cross-Origin-Embedder-Policy": "require-corp",
});
config.devServer.proxy = [
    {
        context: ["/api"],
        target: "http://127.0.0.1:8080",
        changeOrigin: false,
        ws: true,
    },
];

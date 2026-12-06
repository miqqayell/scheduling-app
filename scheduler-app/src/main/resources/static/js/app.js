document.addEventListener("htmx:configRequest", (event) => {
    const token = document.querySelector('meta[name="_csrf"]');
    const header = document.querySelector('meta[name="_csrf_header"]');
    if (token && header) {
        event.detail.headers[header.content] = token.content;
    }
});

function closeSheet() {
    const sheet = document.getElementById("sheet");
    if (sheet) {
        sheet.innerHTML = "";
    }
}

document.addEventListener("click", (event) => {
    if (event.target.closest("[data-close-sheet]") || event.target.classList.contains("sheet-backdrop")) {
        closeSheet();
    }
});

document.addEventListener("keydown", (event) => {
    if (event.key === "Escape") {
        closeSheet();
    }
});

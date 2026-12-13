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

let held = null;

function arrangeGrid() {
    return document.querySelector("[data-arrange-url]");
}

function holdFrom(element) {
    return {
        element,
        employeeId: element.dataset.person,
        shiftId: element.dataset.shift || null,
        date: element.dataset.day || null
    };
}

function showWhereTheyCanWork(item) {
    held = item;
    item.element.classList.add("is-held");
    document.querySelectorAll("[data-drop-day]").forEach((day) => {
        const fit = document.querySelector(
            `.person-chip[data-person="${item.employeeId}"] [data-fit-day="${day.dataset.dropDay}"]`);
        const hint = day.querySelector(".drop-hint");
        day.classList.add(`drop-${fit ? fit.dataset.state : "none"}`);
        hint.textContent = fit ? fit.textContent.trim() : "";
        hint.hidden = !fit;
    });
}

function letGo() {
    if (held) {
        held.element.classList.remove("is-held");
    }
    held = null;
    document.querySelectorAll("[data-drop-day]").forEach((day) => {
        day.classList.remove("drop-available", "drop-none", "drop-working", "drop-over");
        day.querySelector(".drop-hint").hidden = true;
    });
    document.querySelectorAll(".shift-card.drop-over").forEach((card) => card.classList.remove("drop-over"));
}

function replaceTarget(element) {
    const card = element.closest(".shift-card[data-shift]");
    return card && held && !held.shiftId && card.dataset.person !== held.employeeId ? card : null;
}

function openArrange(item, date, shiftId) {
    const query = new URLSearchParams({employeeId: item.employeeId, date});
    if (shiftId) {
        query.set("shiftId", shiftId);
    }
    htmx.ajax("GET", `${arrangeGrid().dataset.arrangeUrl}?${query}`, {target: "#sheet", swap: "innerHTML"});
}

function placeOn(target) {
    const item = held;
    const day = target.closest("[data-drop-day]");
    if (!item || !day) {
        return;
    }
    const replaced = replaceTarget(target);
    const date = day.dataset.dropDay;
    letGo();
    if (item.shiftId && item.date === date) {
        return;
    }
    openArrange(item, date, replaced ? replaced.dataset.shift : item.shiftId);
}

document.addEventListener("dragstart", (event) => {
    const source = event.target.closest && event.target.closest("[data-draggable]");
    if (!source || !arrangeGrid()) {
        return;
    }
    letGo();
    event.dataTransfer.effectAllowed = "move";
    event.dataTransfer.setData("text/plain", source.dataset.person);
    const item = holdFrom(source);
    held = item;
    setTimeout(() => {
        if (held === item) {
            showWhereTheyCanWork(item);
        }
    }, 0);
});

document.addEventListener("dragover", (event) => {
    const day = held && event.target.closest("[data-drop-day]");
    if (!day) {
        return;
    }
    event.preventDefault();
    const over = replaceTarget(event.target) || day;
    if (!over.classList.contains("drop-over")) {
        document.querySelectorAll(".drop-over").forEach((element) => element.classList.remove("drop-over"));
        over.classList.add("drop-over");
    }
});

document.addEventListener("drop", (event) => {
    if (held && event.target.closest("[data-drop-day]")) {
        event.preventDefault();
        placeOn(event.target);
    }
});

document.addEventListener("dragend", letGo);

function activate(target) {
    const chip = target.closest(".person-chip[data-draggable]");
    if (chip) {
        const same = held && held.element === chip;
        letGo();
        if (!same) {
            showWhereTheyCanWork(holdFrom(chip));
        }
        return true;
    }
    if (held && target.closest("[data-drop-day]")) {
        placeOn(target);
        return true;
    }
    const card = target.closest(".shift-card[data-draggable]");
    if (card) {
        openArrange(holdFrom(card), card.dataset.day, card.dataset.shift);
        return true;
    }
    letGo();
    return false;
}

document.addEventListener("click", (event) => {
    if (arrangeGrid() && activate(event.target)) {
        event.preventDefault();
        event.stopPropagation();
    }
}, true);

document.addEventListener("keydown", (event) => {
    if (!arrangeGrid()) {
        return;
    }
    if (event.key === "Escape") {
        letGo();
    } else if ((event.key === "Enter" || event.key === " ") && event.target.matches("[data-draggable]") && activate(event.target)) {
        event.preventDefault();
    }
});

document.addEventListener("htmx:beforeSwap", (event) => {
    if (event.detail.target === document.body) {
        held = null;
    }
});

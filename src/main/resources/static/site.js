"use strict";

const byId = id => document.getElementById(id);
const catalog = byId("catalog");
const favorites = [...document.querySelectorAll(".favorite")];
const storageKey = "company-hoteis:favorites";
let saved = new Set();
let noticeTimer;

function notify(message) {
    clearTimeout(noticeTimer);
    byId("notice").textContent = message;
    noticeTimer = setTimeout(() => byId("notice").textContent = "", 3000);
}

byId("help").onclick = () => byId("guide").showModal();
for (const button of document.querySelectorAll(".copy")) {
    button.onclick = async () => {
        const card = button.closest(".address");
        const text = ["h3", "p"].map(selector => card.querySelector(selector).innerText).join(" · ");
        try {
            await navigator.clipboard.writeText(text);
            notify("Endereço copiado");
        } catch {
            window.prompt("Copie o endereço", text);
        }
    };
}

function refreshFavorites() {
    for (const button of favorites) {
        const selected = saved.has(button.dataset.id);
        button.setAttribute("aria-pressed", String(selected));
        button.title = selected ? "Remover dos favoritos" : "Adicionar aos favoritos";
    }
}

function loadFavorites() {
    try {
        saved = new Set(JSON.parse(localStorage.getItem(storageKey) || "[]"));
    } catch {
        // Private browsing may block persistent storage.
    }
    refreshFavorites();
    if (catalog) render();
}

for (const button of favorites) {
    button.onclick = () => {
        const id = button.dataset.id;
        const removing = saved.has(id);
        if (removing) saved.delete(id);
        else saved.add(id);
        try {
            localStorage.setItem(storageKey, JSON.stringify([...saved]));
            notify(removing ? "Removido dos favoritos" : "Adicionado aos favoritos");
        } catch {
            notify("O navegador não permite salvar favoritos permanentemente.");
        }
        refreshFavorites();
        if (catalog) render();
    };
}

function normalize(value) {
    return value.toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "");
}

const cards = [...document.querySelectorAll(".hotel")].map(element => {
    const name = element.querySelector("h3").textContent;
    const email = element.querySelector(".email").textContent;
    const phone = element.querySelector(".phone").textContent;
    return {
        element, name, id: element.querySelector(".favorite").dataset.id,
        text: normalize([name, email, phone].join(" ")), digits: phone.replace(/\D/g, "")
    };
});

function render() {
    const query = normalize(byId("query").value.trim());
    const phone = /^[+()\d -]+$/.test(query) ? query.replace(/\D/g, "") : "";
    const onlySaved = catalog.dataset.page === "favoritos";
    let count = 0;
    for (const card of cards) {
        const matches = card.text.includes(query) || (phone && card.digits.includes(phone));
        card.element.hidden = !matches || (onlySaved && !saved.has(card.id));
        if (!card.element.hidden) count++;
    }
    byId("count").textContent = count;
    byId("empty").hidden = Boolean(count || onlySaved || query);
    byId("no-favorites").hidden = Boolean(count || !onlySaved || query);
    byId("no-matches").hidden = Boolean(count || !query);
}

function sortCards() {
    const order = byId("order").value;
    cards.sort((a, b) => {
        if (order === "az" || order === "za") {
            return a.name.localeCompare(b.name, "pt-BR") * (order === "az" ? 1 : -1);
        }
        return order === "recent" ? b.id - a.id : a.id - b.id;
    });
    byId("hotels").append(...cards.map(card => card.element));
}

function view(mode) {
    byId("hotels").classList.toggle("rows", mode === "list");
    for (const id of ["grid", "list"]) byId(id).setAttribute("aria-pressed", String(mode === id));
}

if (catalog) {
    byId("query").oninput = render;
    byId("order").onchange = sortCards;
    byId("clear").onclick = () => {
        byId("query").value = "";
        render();
        byId("query").focus();
    };
    for (const id of ["grid", "list"]) byId(id).onclick = () => view(id);
    sortCards();
}
loadFavorites();
window.addEventListener("storage", loadFavorites);
window.addEventListener("pageshow", loadFavorites);

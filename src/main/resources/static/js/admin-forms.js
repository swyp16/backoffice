const blankText = /^[\p{White_Space}\u001c-\u001f\uFEFF]*$/u;

for (const form of document.querySelectorAll("[data-required-text-form]")) {
    const fields = form.querySelectorAll("input[type='text'][required], textarea[required]");
    const save = form.querySelector("button[type='submit']");
    const updateSave = () => {
        save.disabled = Array.from(fields).some(field => blankText.test(field.value))
            || !form.checkValidity();
    };
    form.addEventListener("input", updateSave);
    window.addEventListener("pageshow", updateSave);
    updateSave();
}

for (const row of document.querySelectorAll("[data-link-row]")) {
    const link = row.querySelector("a");
    row.addEventListener("click", event => {
        if (!event.target.closest("a") && !window.getSelection().toString()) {
            link.click();
        }
    });
}

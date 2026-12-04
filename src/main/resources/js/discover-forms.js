((forms) => {

    const NOT_FIELDS = new Set(["submit", "button", "reset", "image"]);
    const GROUPED = new Set(["radio", "checkbox"]);

    const attribute = (element, name) => {
        const raw = element.getAttribute(name);
        return raw === null || raw.trim() === "" ? null : raw;
    };

    const length = (element, name) => {
        const parsed = Number.parseInt(attribute(element, name), 10);
        return Number.isInteger(parsed) && parsed >= 0 ? parsed : null;
    };

    const fieldType = (element) => {
        const tag = element.tagName.toLowerCase();
        return tag === "input" ? element.type : tag;
    };

    const defaultValue = (element, type) => {
        if (type === "select") return element.options.length > 0 ? element.value : null;
        if (type === "textarea") return element.defaultValue === "" ? null : element.defaultValue;
        if (GROUPED.has(type)) return element.checked ? element.value : null;
        return element.hasAttribute("value") ? element.getAttribute("value") : null;
    };

    const optionsOf = (element, type) => {
        if (type === "select") {
            return Array.from(element.options).filter(o => !o.disabled).map(o => o.value);
        }
        return GROUPED.has(type) ? [element.value] : [];
    };

    const describe = (element, type) => ({
        name: element.name,
        type: type,
        required: element.required,
        value: defaultValue(element, type),
        constraints: {
            min: attribute(element, "min"),
            max: attribute(element, "max"),
            step: attribute(element, "step"),
            pattern: attribute(element, "pattern"),
            minLength: length(element, "minlength"),
            maxLength: length(element, "maxlength"),
        },
        options: optionsOf(element, type),
    });

    const fieldsOf = (form) => {
        const fields = [];
        const groups = new Map();

        Array.from(form.elements)
            .filter(el => ["input", "select", "textarea"].includes(el.tagName.toLowerCase()))
            .filter(el => el.name && !el.disabled && !NOT_FIELDS.has(el.type))
            .forEach(el => {
                const type = fieldType(el);
                const key = GROUPED.has(type) ? type + ":" + el.name : null;
                const existing = key && groups.get(key);

                if (existing) {
                    existing.options.push(el.value);
                    existing.required = existing.required || el.required;
                    if (el.checked && existing.value === null) existing.value = el.value;
                    return;
                }
                const field = describe(el, type);
                fields.push(field);
                if (key) groups.set(key, field);
            });

        return fields;
    };

    return forms.map(form => ({
        action: form.action,
        method: form.method,
        enctype: form.enctype,
        fields: fieldsOf(form),
    }))
})

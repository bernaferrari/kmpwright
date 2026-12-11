package com.bernaferrari.kmpwright.core

/** Run unchanged against Chromium, WKWebView and Android WebView. */
internal suspend fun verifyLocatorContract(page: Page) {
    page.setContent("""
        <button>Next &gt;&gt;</button><button>Save</button>
        <section><label for="outside">Name</label><label>Inside<input id="inside"></label></section>
        <input id="outside"><input id="check" type="checkbox">
        <input id="value" data-testid="/Save/" placeholder="/Save/">
        <div role="checkbox" aria-checked="mixed" id="mixed"></div>
    """.trimIndent())
    check(page.getByText("/Save/").count() == 0)
    check(page.getByText(Regex("Save")).count() == 1)
    check(page.getByRole("button", name = "/Save/").count() == 0)
    check(page.getByRole("button", name = "Next >>", exact = true).count() == 1)
    check(page.getByText("Next >>", exact = true).count() == 1)
    check(page.getByText(Regex("Next >>")).count() == 1)
    check(page.locator("button").filter(hasText = "/Save/").count() == 0)
    check(page.locator("button").filter(hasText = Regex("Save")).count() == 1)
    check(page.getByTestId("/Save/").getAttribute("id") == "value")
    check(page.getByPlaceholder("/Save/").count() == 1)
    check(page.locator("section").getByLabel("Name").count() == 0)
    check(page.getByLabel("Name").getAttribute("id") == "outside")
    check(page.locator("section").getByLabel("Inside").getAttribute("id") == "inside")

    val checkbox = page.locator("#check")
    page.evaluate("document.querySelector('#check').indeterminate = true")
    check(!checkbox.isChecked())
    check(!page.locator("#mixed").isChecked())
    checkbox.check()
    check(checkbox.isChecked())
    check(page.getByRole("checkbox", checked = true).count() == 1)
    check(page.evaluate("document.querySelector('#check').checked").value == "true")
    page.evaluate("document.querySelector('#check').indeterminate = true")
    checkbox.uncheck()
    check(!checkbox.isChecked())

    val field = page.locator("#value")
    for (value in listOf("__kmpwright_not_an_input__", "__kmpwright_not_an_input__ok")) {
        field.fill(value)
        check(field.inputValue() == value)
        expect(field).toHaveValue(value, timeoutMs = 2_000)
    }

    // A delayed bridge response must never turn an expired assertion into success.
    page.evaluate("""Object.defineProperty(document.querySelector('button'), 'textContent', {
        get: function() { var start = Date.now(); while (Date.now() - start < 250) {} return 'late'; }
    }); true""")
    try {
        expect(page.locator("button").first()).toHaveText("late", timeoutMs = 50)
        error("Accepted a result after the assertion deadline")
    } catch (_: KmpwrightAssertionError) {
        // Expected. A subsequent read must still work after cancellation.
    }
    expect(field).toHaveValue("__kmpwright_not_an_input__ok", timeoutMs = 2_000)
}

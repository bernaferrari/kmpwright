/**
 * Declares `kmpwrightSetNativeValue(el, value)`, which writes through the *prototype* `value` setter of
 * the element's class. Frameworks such as React install their own instance-level value setter to track
 * changes; writing through the prototype setter (then dispatching `input`) is how a real edit looks to
 * them. Shared by the page runtime ([PageHelpers]) and credential login.
 */
function kmpwrightSetNativeValue(el, value) {
  var view = (el.ownerDocument && el.ownerDocument.defaultView) || window;
  var proto = el.tagName === 'TEXTAREA' ? view.HTMLTextAreaElement.prototype
    : el.tagName === 'SELECT' ? view.HTMLSelectElement.prototype : view.HTMLInputElement.prototype;
  var descriptor = Object.getOwnPropertyDescriptor(proto, 'value');
  if (descriptor && descriptor.set) descriptor.set.call(el, value); else el.value = value;
}

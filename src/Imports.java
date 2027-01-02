package com.sohu.inputmethod.sogou;

// Compile-only declarations; never packaged.
class SogouIME extends android.inputmethodservice.InputMethodService {}

class MainImeServiceDel {
  static SogouIME dey() {
    throw new AssertionError();
  }
}

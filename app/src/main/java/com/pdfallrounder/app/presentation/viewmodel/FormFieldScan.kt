package com.pdfallrounder.app.presentation.viewmodel

/** True as soon as any page in 0 until [pageCount] reports at least one item. */
internal fun anyPageHasItems(pageCount: Int, countOnPage: (Int) -> Int): Boolean {
    for (page in 0 until pageCount) {
        if (countOnPage(page) > 0) return true
    }
    return false
}

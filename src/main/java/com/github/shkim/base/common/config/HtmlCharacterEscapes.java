package com.github.shkim.base.common.config;

import com.fasterxml.jackson.core.SerializableString;
import com.fasterxml.jackson.core.io.CharacterEscapes;
import com.fasterxml.jackson.core.io.SerializedString;
import org.apache.commons.text.StringEscapeUtils;

/**
 * JSON 응답의 HTML 의미 문자를 엔티티로 변환하는 Jackson 이스케이프 정책.
 */
public class HtmlCharacterEscapes extends CharacterEscapes {

    private final int[] asciiEscapes;

    /** HTML 문맥에서 의미를 갖는 문자의 커스텀 이스케이프 대상 등록. */
    public HtmlCharacterEscapes() {
        asciiEscapes = CharacterEscapes.standardAsciiEscapesForJSON();
        asciiEscapes['<'] = CharacterEscapes.ESCAPE_CUSTOM;
        asciiEscapes['>'] = CharacterEscapes.ESCAPE_CUSTOM;
        asciiEscapes['\"'] = CharacterEscapes.ESCAPE_CUSTOM;
        asciiEscapes['\''] = CharacterEscapes.ESCAPE_CUSTOM;
        asciiEscapes['&'] = CharacterEscapes.ESCAPE_CUSTOM;
    }

    /** Jackson 직렬화기에 적용할 ASCII 이스케이프 매핑 반환. */
    @Override
    public int[] getEscapeCodesForAscii() {
        return asciiEscapes;
    }

    /** 커스텀 대상 문자의 HTML4 엔티티 변환. */
    @Override
    public SerializableString getEscapeSequence(int ch) {
        char charAt = (char) ch;
        return new SerializedString(StringEscapeUtils.escapeHtml4(Character.toString(charAt)));
    }
}

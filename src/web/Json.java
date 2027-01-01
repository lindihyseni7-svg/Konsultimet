package web;

import java.lang.reflect.RecordComponent;
import java.util.Map;

/** Writes JSON. The server never reads any, because forms are enough for what it is asked. */
public final class Json {
    private Json() {
    }

    public static String write(Object value) {
        StringBuilder out = new StringBuilder();
        write(value, out);
        return out.toString();
    }

    private static void write(Object value, StringBuilder out) {
        switch (value) {
            case null -> out.append("null");
            case Number number -> out.append(number);
            case Boolean flag -> out.append(flag);
            case Map<?, ?> map -> {
                String comma = "{";
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    out.append(comma);
                    text(entry.getKey().toString(), out);
                    out.append(':');
                    write(entry.getValue(), out);
                    comma = ",";
                }
                out.append(map.isEmpty() ? "{}" : "}");
            }
            case Iterable<?> list -> {
                out.append('[');
                String comma = "";
                for (Object one : list) {
                    out.append(comma);
                    write(one, out);
                    comma = ",";
                }
                out.append(']');
            }
            case int[] numbers -> write(java.util.Arrays.stream(numbers).boxed().toList(), out);
            case Record record -> {
                Map<String, Object> fields = new java.util.LinkedHashMap<>();
                try {
                    for (RecordComponent part : record.getClass().getRecordComponents()) {
                        fields.put(part.getName(), part.getAccessor().invoke(record));
                    }
                } catch (ReflectiveOperationException problem) {
                    throw new IllegalStateException(problem);
                }
                write(fields, out);
            }
            default -> text(value.toString(), out);
        }
    }

    private static void text(String text, StringBuilder out) {
        out.append('"');
        for (char one : text.toCharArray()) {
            if (one == '"' || one == '\\') {
                out.append('\\').append(one);
            } else if (one < 32) {
                out.append("\\u%04x".formatted((int) one));
            } else {
                out.append(one);
            }
        }
        out.append('"');
    }
}

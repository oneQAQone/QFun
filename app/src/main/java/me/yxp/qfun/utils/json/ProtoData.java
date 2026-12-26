package me.yxp.qfun.utils.json;

import com.google.protobuf.ByteString;
import com.google.protobuf.CodedInputStream;
import com.google.protobuf.CodedOutputStream;
import com.google.protobuf.UnknownFieldSet;
import com.google.protobuf.WireFormat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.function.UnaryOperator;


public class ProtoData {
    private final HashMap<Integer, List<Object>> values = new HashMap<>();

    private static int payloadOffset(byte[] packet) {
        return packet.length >= 4 && packet[0] == 0 && ByteBuffer.wrap(packet).getInt() == packet.length ? 4 : 0;
    }

    public static UnknownFieldSet readPacket(byte[] packet) {
        int offset = payloadOffset(packet);
        return readFields(CodedInputStream.newInstance(packet, offset, packet.length - offset));
    }

    private static UnknownFieldSet readFields(CodedInputStream input) {
        try {
            return UnknownFieldSet.parseFrom(input);
        } catch (IOException e) {
            return null;
        }
    }

    public static Long readLong(UnknownFieldSet fields, int number) {
        List<Long> values = fields.getField(number).getVarintList();
        return values.isEmpty() ? null : values.get(0);
    }

    private static ByteString readBytes(UnknownFieldSet fields, int number) {
        List<ByteString> values = fields.getField(number).getLengthDelimitedList();
        return values.isEmpty() ? null : values.get(0);
    }

    public static String readString(UnknownFieldSet fields, int number) {
        ByteString bytes = readBytes(fields, number);
        return bytes != null && bytes.isValidUtf8() ? bytes.toStringUtf8() : null;
    }

    public static UnknownFieldSet readMessage(UnknownFieldSet fields, int number) {
        ByteString bytes = readBytes(fields, number);
        return bytes == null ? null : readFields(bytes.newCodedInput());
    }

    public static List<UnknownFieldSet> readMessages(UnknownFieldSet fields, int number) {
        List<UnknownFieldSet> messages = new ArrayList<>();
        for (ByteString bytes : fields.getField(number).getLengthDelimitedList()) {
            UnknownFieldSet message = readFields(bytes.newCodedInput());
            if (message != null) messages.add(message);
        }
        return messages;
    }

    public static byte[] rewriteStrings(byte[] packet, UnaryOperator<String> transform, int[]... paths) {
        int offset = payloadOffset(packet);
        try {
            byte[] result = rewriteStrings(packet, offset, packet.length - offset, Arrays.asList(paths), 0, transform);
            if (result != null && offset != 0) ByteBuffer.wrap(result).putInt(result.length);
            return result;
        } catch (IOException e) {
            return null;
        }
    }

    private static byte[] rewriteStrings(byte[] packet, int offset, int size, List<int[]> paths,
                                         int depth, UnaryOperator<String> transform) throws IOException {
        CodedInputStream in = CodedInputStream.newInstance(packet, offset, size);
        ByteArrayOutputStream bytes = null;
        CodedOutputStream out = null;
        int cursor = depth == 0 ? 0 : offset;
        List<int[]> matches = new ArrayList<>();
        for (int tag; (tag = in.readTag()) != 0; ) {
            int number = WireFormat.getTagFieldNumber(tag);
            matches.clear();
            boolean isString = false;
            if (WireFormat.getTagWireType(tag) == WireFormat.WIRETYPE_LENGTH_DELIMITED) {
                for (int[] path : paths) {
                    if (path.length <= depth || path[depth] != number) continue;
                    if (path.length == depth + 1) isString = true;
                    else matches.add(path);
                }
            }
            if (!isString && matches.isEmpty()) {
                if (!in.skipField(tag)) throw new IOException("Unexpected end group");
                continue;
            }
            int lengthOffset = offset + in.getTotalBytesRead();
            byte[] replacement;
            if (isString) {
                String value = in.readStringRequireUtf8();
                String updated = transform.apply(value);
                if (value.equals(updated)) continue;
                replacement = updated.getBytes(StandardCharsets.UTF_8);
            } else {
                int length = in.readUInt32();
                int start = offset + in.getTotalBytesRead();
                in.skipRawBytes(length);
                replacement = rewriteStrings(packet, start, length, matches, depth + 1, transform);
                if (replacement == null) continue;
            }
            if (out == null) {
                bytes = new ByteArrayOutputStream(size);
                out = CodedOutputStream.newInstance(bytes, 256);
            }
            out.writeRawBytes(packet, cursor, lengthOffset - cursor);
            out.writeByteArrayNoTag(replacement);
            cursor = offset + in.getTotalBytesRead();
        }
        if (out == null) return null;
        out.writeRawBytes(packet, cursor, offset + size - cursor);
        out.flush();
        return bytes.toByteArray();
    }

    private byte[] getUnpPackage(byte[] b) {
        if (b == null) {
            return null;
        }
        if (b.length < 4) {
            return b;
        }
        if ((b[0] & 0xFF) == 0) {
            return Arrays.copyOfRange(b, 4, b.length);
        } else {
            return b;
        }
    }

    public void fromJSON(JSONObject json) {
        try {
            Iterator<String> key_it = json.keys();
            while (key_it.hasNext()) {
                String key = key_it.next();
                int k = Integer.parseInt(key);
                Object value = json.get(key);
                if (value instanceof JSONObject) {
                    ProtoData newProto = new ProtoData();
                    newProto.fromJSON((JSONObject) value);
                    putValue(k, newProto);
                } else if (value instanceof JSONArray arr) {
                    for (int i = 0; i < arr.length(); i++) {
                        Object arr_obj = arr.get(i);
                        if (arr_obj instanceof JSONObject) {
                            ProtoData newProto = new ProtoData();
                            newProto.fromJSON((JSONObject) arr_obj);
                            putValue(k, newProto);
                        } else {
                            putValue(k, arr_obj);
                        }
                    }
                } else {
                    putValue(k, value);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void putValue(int key, Object value) {
        List<Object> list = values.computeIfAbsent(key, k -> new ArrayList<>());
        list.add(value);
    }

    public void fromBytes(byte[] b) throws IOException {
        b = getUnpPackage(b);
        CodedInputStream in = CodedInputStream.newInstance(b);
        while (in.getBytesUntilLimit() > 0) {
            int tag = in.readTag();
            int fieldNumber = tag >>> 3;
            int wireType = tag & 7;
            if (wireType == 4 || wireType == 3 || wireType > 5)
                throw new IOException("Unexpected wireType: " + wireType);
            switch (wireType) {
                case 0:
                    putValue(fieldNumber, in.readInt64());
                    break;
                case 1:
                    putValue(fieldNumber, in.readRawVarint64());
                    break;
                case 2: {
                    byte[] subBytes = in.readByteArray();
                    try {
                        ProtoData sub_data = new ProtoData();
                        sub_data.fromBytes(subBytes);
                        putValue(fieldNumber, sub_data);
                    } catch (Exception e) {

                        String decoded = new String(subBytes);

                        putValue(fieldNumber, decoded);

                    }
                    break;
                }
                case 5:
                    putValue(fieldNumber, in.readFixed32());
                    break;
                default:
                    putValue(fieldNumber, "Unknown wireType: " + wireType);
                    break;
            }
        }
    }

    public JSONObject toJSON() throws Exception {
        JSONObject obj = new JSONObject();
        for (Integer k_index : values.keySet()) {
            List<?> list = values.get(k_index);

            if (list.size() > 1) {
                JSONArray arr = new JSONArray();
                for (Object o : list) {
                    arr.put(valueToText(o));
                }
                obj.put(String.valueOf(k_index), arr);
            } else {
                for (Object o : list) {
                    obj.put(String.valueOf(k_index), valueToText(o));
                }
            }
        }
        return obj;
    }

    private Object valueToText(Object value) throws Exception {
        if (value instanceof ProtoData data) {
            return data.toJSON();
        } else {
            return value;
        }
    }

    public byte[] toBytes() {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        CodedOutputStream out = CodedOutputStream.newInstance(bos);
        try {
            for (Integer k_index : values.keySet()) {
                List<?> list = values.get(k_index);

                for (Object o : list) {
                    if (o instanceof Long) {
                        long l = (Long) o;
                        out.writeInt64(k_index, l);
                    } else if (o instanceof String s) {
                        out.writeByteArray(k_index, s.getBytes());
                    } else if (o instanceof ProtoData data) {
                        byte[] subBytes = data.toBytes();
                        out.writeByteArray(k_index, subBytes);
                    } else if (o instanceof Integer) {
                        int i = (Integer) o;
                        out.writeInt32(k_index, i);
                    }
                }
            }
            out.flush();
            return bos.toByteArray();
        } catch (Exception e) {
            return new byte[0];
        }
    }
}

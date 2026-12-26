package javax.xml.stream;
public class XMLStreamException extends Exception {
    private Location location;
    private Throwable nested;
    public XMLStreamException() { super(); }
    public XMLStreamException(String msg) { super(msg); }
    public XMLStreamException(String msg, Location location) { super(msg); this.location = location; }
    public XMLStreamException(String msg, Location location, Throwable nested) {
        super(msg, nested); this.location = location; this.nested = nested;
    }
    public XMLStreamException(String msg, Throwable nested) { super(msg, nested); this.nested = nested; }
    public XMLStreamException(Throwable nested) { super(nested); this.nested = nested; }
    public Location getLocation() { return location; }
    public Throwable getNestedException() { return nested; }
    public String getMessage() {
        String base = super.getMessage();
        if (location == null) return base;
        StringBuilder sb = new StringBuilder();
        if (base != null) sb.append(base);
        sb.append("\n at [row,col {system-id}]: [");
        sb.append(location.getLineNumber()).append(',').append(location.getColumnNumber());
        sb.append(" {").append(location.getSystemId()).append("}]");
        return sb.toString();
    }
}

package se.c8soft.curldesk.model;

public record CurlResponse(int exitCode, int status, double seconds, long downloaded, 
                           String contentType, String headers, byte[] body, boolean cancelled, String note) {
    public CurlResponse { body = body.clone(); }
    @Override public byte[] body() { return body.clone(); }
    @Override public String toString() { return "CurlResponse[exit=" + exitCode + ", HTTP=" + status + "]"; }
}

package io.github.systemsdesignchallenger.urlshortener.adapters.in.web;

import io.github.systemsdesignchallenger.urlshortener.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class BodySizeFilter extends OncePerRequestFilter {
  private final int maxBodyBytes;

  public BodySizeFilter(AppProperties properties) {
    this.maxBodyBytes = properties.maxBodyBytes();
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    long declared = request.getContentLengthLong();
    if (declared > maxBodyBytes) {
      reject(response);
      return;
    }
    filterChain.doFilter(new BoundedRequest(request, maxBodyBytes), response);
  }

  private static void reject(HttpServletResponse response) throws IOException {
    response.setStatus(413);
    response.setContentType("application/problem+json");
    response.getWriter().write(
        "{\"title\":\"Payload Too Large\",\"status\":413,\"detail\":\"Request body exceeds the configured limit\"}");
  }

  private static final class BoundedRequest extends HttpServletRequestWrapper {
    private final int maxBodyBytes;

    private BoundedRequest(HttpServletRequest request, int maxBodyBytes) {
      super(request);
      this.maxBodyBytes = maxBodyBytes;
    }

    @Override
    public ServletInputStream getInputStream() throws IOException {
      return new BoundedServletInputStream(super.getInputStream(), maxBodyBytes);
    }
  }

  private static final class BoundedServletInputStream extends ServletInputStream {
    private final ServletInputStream delegate;
    private final int maxBodyBytes;
    private int read;

    private BoundedServletInputStream(ServletInputStream delegate, int maxBodyBytes) {
      this.delegate = delegate;
      this.maxBodyBytes = maxBodyBytes;
    }

    @Override
    public int read() throws IOException {
      int value = delegate.read();
      if (value >= 0) {
        count(1);
      }
      return value;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
      int n = delegate.read(buffer, offset, length);
      if (n > 0) {
        count(n);
      }
      return n;
    }

    private void count(int n) throws IOException {
      read += n;
      if (read > maxBodyBytes) {
        throw new IOException("Request body exceeds the configured limit");
      }
    }

    @Override
    public boolean isFinished() {
      return delegate.isFinished();
    }

    @Override
    public boolean isReady() {
      return delegate.isReady();
    }

    @Override
    public void setReadListener(ReadListener readListener) {
      delegate.setReadListener(readListener);
    }
  }
}

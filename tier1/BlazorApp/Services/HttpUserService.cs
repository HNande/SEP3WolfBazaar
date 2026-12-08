using System.Net;
using System.Text.Json;
using BlazorApp.DTO;

namespace BlazorApp.Services;

public class HttpUserService : IUserService
{
    private readonly HttpClient _http;

    public HttpUserService(HttpClient httpClient)
    {
        _http = httpClient;
    }

    private record RegisteredMember(string FirstName, string LastName, string Username, string? Email, int MemberId = 0);
    private record LoginResponse(string MemberName, string? Email = null, int Id = 0, string? FirstName = null, string? LastName = null);

    public async Task<UserDto> RegisterAsync(CreateUserDto dto)
    {
        var response = await _http.PostAsJsonAsync("api/member", new
        {
            firstName = dto.FirstName.Trim(),
            lastName = dto.LastName.Trim(),
            username = dto.MemberName.Trim(),
            email = dto.MemberEmail.Trim(),
            password = dto.Password
        });

        if (!response.IsSuccessStatusCode)
            throw new Exception(await ReadErrorAsync(response));

        var member = await response.Content.ReadFromJsonAsync<RegisteredMember>()
                     ?? throw new InvalidOperationException("Failed to deserialize member response.");

        return new UserDto
        {
            Id = member.MemberId,
            MemberName = member.Username,
            MemberEmail = member.Email ?? dto.MemberEmail.Trim()
        };
    }

    public async Task<UserDto> LoginAsync(string userName, string password)
    {
        var response = await _http.PostAsJsonAsync("api/auth/login", new
        {
            username = userName.Trim(),
            password
        });

        if (response.StatusCode == HttpStatusCode.Unauthorized)
            throw new Exception("Wrong user name or password.");
        if (!response.IsSuccessStatusCode)
            throw new Exception(await ReadErrorAsync(response));

        var loginResult = await response.Content.ReadFromJsonAsync<LoginResponse>()
                          ?? throw new InvalidOperationException("Failed to deserialize user response.");

        return new UserDto
        {
            Id = loginResult.Id,
            MemberName = loginResult.MemberName,
            MemberEmail = loginResult.Email ?? string.Empty,
            FirstName = loginResult.FirstName ?? string.Empty,
            LastName = loginResult.LastName ?? string.Empty
        };
    }

    private static async Task<string> ReadErrorAsync(HttpResponseMessage response)
    {
        try
        {
            var error = await response.Content.ReadFromJsonAsync<ApiErrorDto>();
            if (!string.IsNullOrWhiteSpace(error?.Message))
                return error.Message;
        }
        catch (Exception ex) when (ex is JsonException or NotSupportedException)
        {
        }

        return $"Request failed (HTTP {(int)response.StatusCode} {response.ReasonPhrase})";
    }
    
    public async Task<UserDto?> GetUserByIdAsync(int id)
    {
        var response = await _http.GetAsync($"api/member/{id}");

        if (response.StatusCode == HttpStatusCode.NotFound)
            return null;
        if (!response.IsSuccessStatusCode)
            throw new Exception(await ReadErrorAsync(response));

        return await response.Content.ReadFromJsonAsync<UserDto>()
               ?? throw new InvalidOperationException("Failed to deserialize user response.");
    }
}
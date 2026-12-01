package vn.rikkei.cinemabox.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class CustomerRequest {
    @NotBlank(message = "fullName không được để trống")
    @Size(min = 2, max = 80, message = "fullName phải từ 2 đến 80 ký tự")
    private String fullName;

    @NotBlank(message = "email không được để trống")
    @Email(message = "email không đúng định dạng")
    @Size(max = 150, message = "email tối đa 150 ký tự")
    private String email;

    @Pattern(regexp = "^0\\d{9}$", message = "phone phải gồm đúng 10 chữ số, bắt đầu bằng 0")
    private String phone;

    @Pattern(regexp = "^(STANDARD|GOLD)$", message = "memberLevel chỉ nhận STANDARD hoặc GOLD")
    private String memberLevel;

    public CustomerRequest() {
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName == null ? null : fullName.trim();
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email == null ? null : email.trim();
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone == null || phone.isBlank() ? null : phone.trim();
    }

    public String getMemberLevel() {
        return memberLevel;
    }

    public void setMemberLevel(String memberLevel) {
        this.memberLevel = memberLevel == null || memberLevel.isBlank() ? null : memberLevel.trim();
    }
}
